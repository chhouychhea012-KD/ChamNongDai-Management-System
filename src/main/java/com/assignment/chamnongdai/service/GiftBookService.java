package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GiftBookService {
    private final Store db;

    public GiftBookService(Store db) {
        this.db = db;
    }

    private static final String GIFT_COLUMNS = """
            SELECT g.*,status.usd,status.khr,status.pending,status.financial_status,status.has_items,status.has_open_request,
                   status.pending_usd,status.pending_khr,u.display_name AS cashier,g.created_at AT TIME ZONE 'Asia/Phnom_Penh' AS recorded_local
            """;
    private static final String GIFTS = GIFT_COLUMNS + """
            FROM effective_gift g JOIN gift_financial_status status ON status.event_id=g.event_id AND status.gift_id=g.id JOIN app_user u ON u.id=g.created_by
            WHERE g.event_id=?
            """;

    private static final String ITEM_DESCRIPTIONS = """
            coalesce((SELECT string_agg(CASE WHEN i.quantity=1 THEN i.description
                            ELSE i.quantity::text||' × '||i.description END, ', ' ORDER BY i.id)
                      FROM gift_item i WHERE i.gift_id=g.id),'') AS items
            """;

    public record JournalFilter(String currency,String method,String state,String search,
                                java.time.LocalDate from,java.time.LocalDate through,int page,String kind,Long station,Long cashier,Long sourceId) {
        public JournalFilter(String currency,String method,String state,String search,java.time.LocalDate from,java.time.LocalDate through,int page){
            this(currency,method,state,search,from,through,page,"ALL",null,null,null);
        }
        public JournalFilter {
            currency=Rules.choice(currency,"ALL","USD","KHR");
            method=Rules.choice(method,"ALL","BANK","QR","CASH");
            state=Rules.choice(state,"ALL","PENDING","CONFIRMED","REJECTED");
            kind=Rules.choice(kind,"ALL","RECEIPT","CORRECTION","VOID","REFUND");
            if((station!=null && station<=0)||(cashier!=null && cashier<=0)||(sourceId!=null && sourceId<=0))
                throw new IllegalArgumentException("Select a positive identifier");
            search=search==null?"":search.trim();
            if(search.length()>160 || page<1 || (from!=null && through!=null && from.isAfter(through)))
                throw new IllegalArgumentException("Check the date range, search and page.");
        }
    }
    public List<Map<String,Object>> journal(long event,boolean ledger,JournalFilter filter){
        String columns=ledger
                ? "l.id,l.kind,l.amount,l.created_at AS recorded_at,p.id AS payment_id,l.fx,coalesce(l.adjustment_id,p.id) AS source_id"
                : "p.id,p.method AS kind,p.amount,g.created_at AS recorded_at,p.id AS payment_id,p.fx,p.id AS source_id";
        String source=ledger ? "ledger_entry l JOIN payment p ON p.event_id=l.event_id AND p.id=l.payment_id" : "payment p";
        String time=ledger ? "l.created_at" : "g.created_at";
        StringBuilder sql=new StringBuilder("SELECT "+columns+"""
                ,p.status,p.reference,p.decision_reason,p.decided_at,p.currency,p.method,
                g.id AS gift_id,g.giver_name,u.display_name AS cashier,g.station_name_at_receipt AS station,v.display_name AS reviewer,
                ra.bank_name,ra.account_suffix,net.net_amount,
                CASE WHEN p.status<>'CONFIRMED' THEN p.status WHEN net.voided THEN 'VOIDED'
                     WHEN net.refunded AND net.net_amount=0 THEN 'REFUNDED' WHEN net.refunded THEN 'PARTIALLY_REFUNDED'
                     WHEN net.corrected THEN 'CORRECTED' ELSE p.status END AS effective_status
                FROM
                """+source+"""
                 JOIN effective_gift g ON g.event_id=p.event_id AND g.id=p.gift_id JOIN app_user u ON g.created_by=u.id
                LEFT JOIN LATERAL (SELECT coalesce(sum(x.amount),0) net_amount,bool_or(x.kind='VOID') voided,
                    bool_or(x.kind='REFUND') refunded,bool_or(x.kind='CORRECTION') corrected FROM ledger_entry x WHERE x.payment_id=p.id) net ON true
                LEFT JOIN app_user v ON v.id=p.verified_by LEFT JOIN receiving_account ra ON ra.id=p.receiving_account_id AND ra.event_id=p.event_id WHERE p.event_id=?
                """);
        java.util.List<Object> args=new java.util.ArrayList<>();args.add(event);
        if(ledger && !"ALL".equals(filter.kind())){sql.append(" AND l.kind=?");args.add(filter.kind());}
        if(filter.station()!=null){sql.append(" AND g.station_at_receipt=?");args.add(filter.station());}
        if(filter.cashier()!=null){sql.append(" AND g.created_by=?");args.add(filter.cashier());}
        if(ledger && filter.sourceId()!=null){sql.append(" AND coalesce(l.adjustment_id,p.id)=?");args.add(filter.sourceId());}
        if(!"ALL".equals(filter.currency())){sql.append(" AND p.currency=?");args.add(filter.currency());}
        if(!"ALL".equals(filter.method())){sql.append(" AND p.method=?");args.add(filter.method());}
        if(!"ALL".equals(filter.state())){sql.append(" AND p.status=?");args.add(filter.state());}
        if(!filter.search().isEmpty()){
            sql.append(" AND (g.giver_name ILIKE ? OR p.reference ILIKE ? OR cast(g.id AS text)=?)");
            args.add("%"+filter.search()+"%");args.add("%"+filter.search()+"%");args.add(filter.search());
        }
        if(filter.from()!=null){
            sql.append(" AND "+time+">=(?::date::timestamp AT TIME ZONE 'Asia/Phnom_Penh')");args.add(filter.from());
        }
        if(filter.through()!=null){
            sql.append(" AND "+time+"<((?::date+1)::timestamp AT TIME ZONE 'Asia/Phnom_Penh')");args.add(filter.through());
        }
        sql.append(ledger?" ORDER BY l.id DESC":" ORDER BY p.id DESC");
        sql.append(" LIMIT 51 OFFSET ?");args.add((filter.page()-1L)*50);
        return db.rows(sql.toString(),args.toArray());
    }

    public Map<String,Object> gift(long event, long gift) {
        return db.one(GIFTS + " AND g.id=?", event, gift);
    }

    record Query(String sql,java.util.List<Object> args){}
    Query eligible(long event,GiftFilter f,Long ownUser){
        var sql=new StringBuilder("SELECT g.*,s.financial_status,s.has_open_request,u.display_name AS cashier FROM effective_gift g JOIN gift_financial_status s ON s.gift_id=g.id JOIN app_user u ON u.id=g.created_by WHERE g.event_id=?");
        var args=new java.util.ArrayList<Object>();args.add(event);
        if(ownUser!=null){sql.append(" AND g.created_by=?");args.add(ownUser);}
        if(!f.q().isEmpty()){
            sql.append(" AND (strpos(lower(g.giver_name),lower(?))>0 OR g.id::text=?)");args.add(f.q());args.add(f.q());
        }
        if(!"ALL".equals(f.side())){sql.append(" AND g.side=?");args.add(f.side());}
        if(!"ALL".equals(f.status())){sql.append(" AND s.financial_status=?");args.add(f.status());}
        if(f.groupName()!=null){sql.append(" AND g.group_label=?");args.add(f.groupName());}
        if(f.ungrouped())sql.append(" AND g.group_label IS NULL");
        if(f.unstationed())sql.append(" AND g.station_at_receipt IS NULL");
        if(f.station()!=null){sql.append(" AND g.station_at_receipt=?");args.add(f.station());}
        if(f.cashier()!=null){sql.append(" AND g.created_by=?");args.add(f.cashier());}
        if(f.from()!=null){sql.append(" AND g.created_at>=(?::date::timestamp AT TIME ZONE 'Asia/Phnom_Penh')");args.add(f.from());}
        if(f.through()!=null){sql.append(" AND g.created_at<((?::date+1)::timestamp AT TIME ZONE 'Asia/Phnom_Penh')");args.add(f.through());}
        if(f.since()!=null){sql.append(" AND g.created_at >= (?::timestamp AT TIME ZONE 'Asia/Phnom_Penh')");args.add(f.since());}
        if(f.until()!=null){sql.append(" AND g.created_at < (?::timestamp AT TIME ZONE 'Asia/Phnom_Penh')");args.add(f.until());}
        return new Query(sql.toString(),args);
    }

    static String lines(GiftFilter f,List<Object> args){
        var sql=new StringBuilder();
        if(!"ALL".equals(f.method())){sql.append(" AND p.method=?");args.add(f.method());}
        if(!"ALL".equals(f.currency())){sql.append(" AND p.currency=?");args.add(f.currency());}
        return sql.toString();
    }

    private Query filtered(long event,GiftFilter f,Long own){
        var base=eligible(event,f,own);
        String query="""
                SELECT e.*,e.created_at AT TIME ZONE 'Asia/Phnom_Penh' AS recorded_local,money.* FROM (
                """+base.sql()+"""
                ) e CROSS JOIN LATERAL (
                    SELECT count(*) AS lines,string_agg(DISTINCT p.method,', ' ORDER BY p.method) AS payment_methods,
                    count(*) FILTER(WHERE p.status='PENDING') AS pending,
                    coalesce(sum(p.amount) FILTER(WHERE p.status='PENDING' AND p.currency='USD'),0) AS pending_usd,
                    coalesce(sum(p.amount) FILTER(WHERE p.status='PENDING' AND p.currency='KHR'),0) AS pending_khr,
                    coalesce(sum(p.amount) FILTER(WHERE p.status='REJECTED' AND p.currency='USD'),0) AS rejected_usd,
                    coalesce(sum(p.amount) FILTER(WHERE p.status='REJECTED' AND p.currency='KHR'),0) AS rejected_khr,
                    coalesce(sum(l.net) FILTER(WHERE p.currency='USD'),0) AS usd,
                    coalesce(sum(l.net) FILTER(WHERE p.currency='KHR'),0) AS khr,
                    coalesce(sum(l.usd_value),0) AS usd_value,coalesce(sum(l.khr_value),0) AS khr_value
                    FROM payment p LEFT JOIN LATERAL (
                        SELECT sum(amount) AS net,sum(CASE WHEN currency='USD' THEN amount ELSE round(amount/fx,12) END) AS usd_value,
                          sum(CASE WHEN currency='KHR' THEN amount ELSE amount*fx END) AS khr_value
                        FROM ledger_entry WHERE payment_id=p.id
                    ) l ON true WHERE p.gift_id=e.id
                """+lines(f,base.args())+") money"+(f.lineFilter()?" WHERE money.lines>0":"");
        return new Query(query,base.args());
    }
    private static String order(GiftFilter filter){
        return switch(filter.sort()){case "NAME" -> "lower(g.giver_name),g.id";case "OLDEST" -> "g.id";default -> "g.id DESC";};
    }
    public Map<String,Object> choices(long event,Long own){
        String select=" FROM effective_gift g WHERE g.event_id=? AND (?::bigint IS NULL OR g.created_by=?) ";
        return Map.of("groups",db.rows("SELECT DISTINCT g.group_label AS name"+select+" AND g.group_label IS NOT NULL ORDER BY name",event,own,own),
                "stations",db.rows("SELECT DISTINCT ON (g.station_at_receipt) g.station_at_receipt AS id,g.station_name_at_receipt AS name"+select+" AND g.station_at_receipt IS NOT NULL ORDER BY g.station_at_receipt,g.id DESC",event,own,own),
                "cashiers",db.rows("SELECT DISTINCT g.created_by AS id,u.display_name AS name FROM effective_gift g JOIN app_user u ON u.id=g.created_by WHERE g.event_id=? AND (?::bigint IS NULL OR g.created_by=?) ORDER BY name,id",event,own,own));
    }
    public Map<String,Object> summary(long event,GiftFilter f,Long own){
        var query=filtered(event,f,own);
        return db.one("""
                SELECT count(*) AS gift_count,coalesce(sum(pending),0) AS pending_count,coalesce(sum(usd),0) AS usd,coalesce(sum(khr),0) AS khr,
                       round(coalesce(sum(usd_value),0),2) AS equivalent,round(coalesce(sum(khr_value),0),0) AS khr_equivalent,
                       coalesce(sum(pending_usd),0) AS pending_usd,coalesce(sum(pending_khr),0) AS pending_khr,
                       coalesce(sum(rejected_usd),0) AS rejected_usd,coalesce(sum(rejected_khr),0) AS rejected_khr
                FROM (
                """+query.sql()+") g",query.args().toArray());
    }
    public record Directory(List<Map<String,Object>> rows,Map<String,Object> totals){}
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Directory directory(long event,GiftFilter f,Long own,int limit,long offset){
        var query=filtered(event,f,own);
        query.args().add(limit);query.args().add(offset);
        var rows=db.rows("SELECT * FROM ("+query.sql()+") g ORDER BY "+order(f)+" LIMIT ? OFFSET ?",query.args().toArray());
        return new Directory(rows,summary(event,f,own));
    }

    public Map<String,Object> totals(long event) {
        return db.one("""
                SELECT coalesce(t.usd,0) AS usd,coalesce(t.khr,0) AS khr,
                       coalesce(t.equivalent,0) AS equivalent,coalesce(t.khr_equivalent,0) AS khr_equivalent
                FROM wedding w LEFT JOIN event_financial_totals t ON t.event_id=w.id WHERE w.id=?
                """, event);
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public List<Map<String,Object>> reportGifts(long event) {
        return reportGifts(event, GiftFilter.all());
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public List<Map<String,Object>> reportGifts(long event, GiftFilter filter) {
        if (filter.parameters().isEmpty()) return fullEventGifts(event);
        var query = filtered(event, filter, null);
        String sql = "SELECT g.*, " + ITEM_DESCRIPTIONS + " FROM (" + query.sql() + ") g ORDER BY " + order(filter);
        return db.rows(sql, query.args().toArray());
    }

    // Merge two event-scoped projections by their primary key. An imported event can have
    // thousands of gifts before PostgreSQL's planner has statistics for its new rows.
    private List<Map<String,Object>> fullEventGifts(long event) {
        var gifts = db.rows("""
                SELECT g.*, u.display_name AS cashier, g.created_at AT TIME ZONE 'Asia/Phnom_Penh' AS recorded_local,
                """ + ITEM_DESCRIPTIONS + """
                FROM effective_gift g JOIN app_user u ON u.id=g.created_by
                WHERE g.event_id=? ORDER BY g.id DESC
                """, event);
        var byId = new java.util.HashMap<Object,Map<String,Object>>(gifts.size());
        for (var gift : gifts) byId.put(gift.get("id"), gift);
        var balances = db.rows("""
                SELECT gift_id,usd,khr,pending,financial_status,has_items,has_open_request,pending_usd,pending_khr
                FROM gift_financial_status WHERE event_id=?
                """, event);
        if (gifts.size() != balances.size()) throw new IllegalStateException("Inconsistent event financial projection.");
        for (var balance : balances) {
            var gift = byId.get(balance.remove("gift_id"));
            if (gift == null) throw new IllegalStateException("Unknown gift in event financial projection.");
            gift.putAll(balance);
        }
        return gifts;
    }
    public record Report(Map<String,Object> totals,List<Map<String,Object>> methods,List<Map<String,Object>> gifts) {}
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Report report(long event){return report(event,GiftFilter.all());}

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Report report(long event,GiftFilter filter){
        Map<String,Object> totals;
        List<Map<String,Object>> methods;
        if(filter.parameters().isEmpty()){
            totals=totals(event);
            methods=db.rows("""
                SELECT p.method,l.currency,sum(l.amount) AS amount FROM ledger_entry l JOIN payment p ON p.id=l.payment_id
                WHERE l.event_id=? GROUP BY p.method,l.currency ORDER BY p.method,l.currency
                """,event);
        }else{
            totals=summary(event,filter,null);
            var base=eligible(event,filter,null);
            methods=db.rows("SELECT p.method,l.currency,sum(l.amount) AS amount FROM ("+base.sql()+") e JOIN payment p ON p.gift_id=e.id JOIN ledger_entry l ON l.payment_id=p.id WHERE true "
                    +lines(filter,base.args())+" GROUP BY p.method,l.currency ORDER BY p.method,l.currency",base.args().toArray());
        }
        return new Report(totals,methods,reportGifts(event,filter));
    }
}
