package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.*;
import java.security.Principal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.dao.DataIntegrityViolationException;
@Controller @RequestMapping("/events/{event}")
public class EventController {
    private final Store db;
    private final Access access;
    private final WeddingService weddings;
    private final FinanceService finance;
    private final GiftBookService giftBook;
    private final CustodyService custody;
    private final BankService bank;
    private final ReportPdf pdf;
    private final GiftIdentityService identities;
    private final ReadinessBoard readinessBoard;
    private final StationRateService stationRates;
    private final EventPageContext pages;
    private final EventOwnership ownership;
    public EventController(Store db, Access access, WeddingService weddings, FinanceService finance,
                           GiftBookService giftBook, CustodyService custody, BankService bank, ReportPdf pdf,
                           GiftIdentityService identities, ReadinessBoard readinessBoard,
                           StationRateService stationRates, EventPageContext pages, EventOwnership ownership) {
        this.db = db;
        this.access = access;
        this.weddings = weddings;
        this.finance = finance;
        this.giftBook = giftBook;
        this.custody = custody;
        this.bank = bank;
        this.pdf = pdf;
        this.identities = identities;
        this.readinessBoard = readinessBoard;
        this.stationRates = stationRates;
        this.pages = pages;
        this.ownership = ownership;
    }
    private static final String[] FINANCE={"OWNER","MANAGER","FINANCE"};
    private static final String[] OPERATE={"OWNER","MANAGER","FINANCE","CASHIER"};
    private long uid(Principal p){return access.id(p);}
    private String init(long event, Principal principal, Model model) {
        return pages.populate(event, uid(principal), model);
    }
    private String action(long event,String page,RedirectAttributes flash,Runnable work){try{work.run();flash.addFlashAttribute("success","Saved successfully");}catch(IllegalArgumentException e){flash.addFlashAttribute("error",e.getMessage());}catch(DataIntegrityViolationException e){flash.addFlashAttribute("error","Operation conflicts with an existing record or database rule.");}return "redirect:/events/"+event+page;}
    @GetMapping public String overview(@PathVariable long event,Principal p,Model m,@RequestParam(defaultValue="1") int historyPage){String role=init(event,p,m);m.addAttribute("ownerTransfers",ownership.pending(event,uid(p)));m.addAttribute("attendance",db.one("SELECT count(*) AS guests,coalesce(sum(invited),0) AS invited,coalesce(sum(attended),0) AS attended FROM guest WHERE event_id=?",event));
        if(Set.of("OWNER","MANAGER").contains(role)){
            m.addAllAttributes(readinessBoard.overview(event,uid(p),historyPage));
        }
        if(Set.of(FINANCE).contains(role)){m.addAttribute("blockers",weddings.blockers(event));m.addAttribute("totals",giftBook.totals(event));m.addAttribute("pending",db.one("SELECT count(*) AS count FROM payment WHERE event_id=? AND status='PENDING'",event));m.addAttribute("sides",db.rows("""
            WITH finances AS (
                SELECT g.side,sum(l.amount) FILTER(WHERE l.currency='USD') AS usd,
                    sum(l.amount) FILTER(WHERE l.currency='KHR') AS khr
                FROM ledger_entry l JOIN payment p ON p.id=l.payment_id JOIN effective_gift g ON g.id=p.gift_id
                WHERE l.event_id=? GROUP BY g.side
            ), attendance AS (
                SELECT side,sum(invited) AS invited,sum(attended) AS attended FROM guest WHERE event_id=? GROUP BY side
            )
            SELECT side,coalesce(f.usd,0) AS usd,coalesce(f.khr,0) AS khr,
                coalesce(a.invited,0) AS invited,coalesce(a.attended,0) AS attended
            FROM (VALUES ('BRIDE',1),('GROOM',2),('SHARED',3)) AS sides(side,position)
            LEFT JOIN finances f USING(side) LEFT JOIN attendance a USING(side) ORDER BY sides.position
            """,event,event));}return "event/overview";}
    @PostMapping("/readiness/tasks")
    public String readinessTask(@PathVariable long event,@RequestParam String check,@RequestParam long assignee,
                                @RequestParam LocalDate due,Principal p,RedirectAttributes flash) {
        return action(event,"",flash,()->readinessBoard.assign(event,uid(p),check,assignee,due));
    }
    @PostMapping("/readiness")
    public String readiness(@PathVariable long event,@RequestParam(defaultValue="false") boolean backup,
                            @RequestParam(defaultValue="false") boolean verification,@RequestParam String evidence,Principal p,RedirectAttributes f) {
        return action(event,"",f,()->weddings.attest(event,uid(p),backup,verification,evidence));
    }
    @PostMapping("/edit") public String edit(@PathVariable long event,@RequestParam String name,@RequestParam(defaultValue="") String bride,@RequestParam(defaultValue="") String groom,@RequestParam String venue,@RequestParam LocalDate date,@RequestParam String fx,@RequestParam(required=false) String auditReason,Principal p,RedirectAttributes f){return action(event,"",f,()->weddings.edit(event,uid(p),name,bride,groom,venue,date,fx,auditReason));}
    @PostMapping("/status") public String status(@PathVariable long event,@RequestParam String next,@RequestParam(required=false) String reason,Principal p,RedirectAttributes f){return action(event,"",f,()->weddings.transition(event,uid(p),next,reason));}
    private static final int PAGE_SIZE = 50;

    private long offset(int page) {
        if (page < 1) throw new IllegalArgumentException("Page must be positive.");
        return ((long) page - 1) * PAGE_SIZE;
    }

    private void addPage(Model model, String key, int page, List<Map<String,Object>> records) {
        model.addAttribute(key, records.subList(0, Math.min(PAGE_SIZE, records.size())));
        model.addAttribute("page", page);
        model.addAttribute("hasNext", records.size() > PAGE_SIZE);
    }

    @GetMapping("/guests")
    public String guests(@PathVariable long event, @ModelAttribute GuestSearch filter,
                         @RequestParam(defaultValue="1") int page, @RequestParam(required=false) Long edit,
                         Principal principal, Model model) {
        String role=init(event, principal, model);
        access.require(event,uid(principal),"OWNER","MANAGER","FINANCE","CASHIER","RECEPTION","VIEWER");
        boolean contacts=Set.of("OWNER","MANAGER","RECEPTION","CASHIER").contains(role);
        model.addAttribute("contacts",contacts);
        model.addAttribute("q",filter.q());model.addAttribute("filter",filter);
        addPage(model,"guests",page,filter.records(db,event,contacts,PAGE_SIZE+1,offset(page)));
        model.addAttribute("groups", db.rows("SELECT * FROM guest_group WHERE event_id=? ORDER BY display_order,name,id", event));
        if (edit != null && contacts) model.addAttribute("editing", db.one("SELECT * FROM guest WHERE event_id=? AND id=? AND NOT archived", event, edit));
        return "event/guests";
    }
    @PostMapping("/guests/save") public String guest(@PathVariable long event,@RequestParam(required=false) Long id,@RequestParam String name,@RequestParam(defaultValue="") String phone,@RequestParam String side,@RequestParam(required=false) Long group,@RequestParam int invited,@RequestParam(defaultValue="false") boolean duplicate,@RequestParam(required=false) String duplicateReason,Principal p,RedirectAttributes f){return action(event,"/guests",f,()->weddings.guest(event,uid(p),id,name,phone,side,group,invited,duplicate,duplicateReason));}
    @PostMapping("/guests/check-in") public String checkin(@PathVariable long event,@RequestParam long guest,@RequestParam int actual,@RequestParam(required=false) Long version,@RequestParam(required=false) String reason,@RequestParam(required=false) UUID key,Principal p,RedirectAttributes f){return action(event,"/guests",f,()->weddings.attendance(event,uid(p),guest,actual,version,reason,key));}
    @PostMapping("/guests/{guest}/archive")
    public String archiveGuest(@PathVariable long event,@PathVariable long guest,@RequestParam boolean archive,Principal p,RedirectAttributes flash){
        return action(event,"/guests",flash,()->weddings.archiveGuest(event,uid(p),guest,archive));
    }
    @PostMapping("/guests/import") public String importGuests(@PathVariable long event,@RequestParam String content,Principal p,RedirectAttributes f){return action(event,"/guests",f,()->weddings.importGuests(event,uid(p),content));}
    @PostMapping("/groups") public String group(@PathVariable long event,@RequestParam String name,Principal p,RedirectAttributes f){return action(event,"/guests",f,()->weddings.group(event,uid(p),name));}
    @GetMapping("/stations/manage")
    public String stations(@PathVariable long event,Principal p,Model m){
        init(event,p,m);m.addAttribute("stations",stationRates.stations(event,uid(p)));return "event/stations";
    }
    @PostMapping("/stations/save")
    public String saveStation(@PathVariable long event,@RequestParam(required=false) Long id,@RequestParam String code,
                              @RequestParam String name,@RequestParam(required=false) String location,@RequestParam(required=false) String side,
                              @RequestParam(defaultValue="false") boolean enabled,@RequestParam(defaultValue="false") boolean cash,
                              @RequestParam(defaultValue="false") boolean bank,@RequestParam(defaultValue="false") boolean qr,
                              Principal p,RedirectAttributes flash){
        var input=new StationRateService.StationForm(id,code,name,location,side,enabled,cash,bank,qr);
        return action(event,"/stations/manage",flash,()->stationRates.saveStation(event,uid(p),input));
    }
    @GetMapping("/rates")
    public String rates(@PathVariable long event,@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate through,Principal p,Model m){
        init(event,p,m);m.addAllAttributes(stationRates.rates(event,uid(p),from,through));m.addAttribute("from",from);m.addAttribute("through",through);
        return "event/rates";
    }
    @PostMapping("/rates")
    public String setRate(@PathVariable long event,@RequestParam String fx,@RequestParam(required=false) java.time.LocalDateTime effective,
                          @RequestParam String source,Principal p,RedirectAttributes flash){
        return action(event,"/rates",flash,()->stationRates.setRate(event,uid(p),fx,effective,source));
    }
    @PostMapping("/rates/{rate}/cancel")
    public String cancelRate(@PathVariable long event,@PathVariable long rate,@RequestParam String reason,Principal p,RedirectAttributes flash){
        return action(event,"/rates",flash,()->stationRates.cancelRate(event,uid(p),rate,reason));
    }
    @GetMapping("/team")
    public String team(@PathVariable long event,Principal p,Model m,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="1") int page) {
        String role=init(event,p,m);access.require(event,uid(p),"OWNER","MANAGER");
        addPage(m,"members",page,db.rows("""
            SELECT em.*,u.display_name,u.email,u.enabled,sh.status AS shift_status,st.name AS station,
                (SELECT count(*) FROM plan_task t WHERE t.event_id=em.event_id AND t.assignee=em.user_id AND NOT t.archived) AS assigned_tasks,
                (SELECT count(*) FROM cashier_shift cs WHERE cs.event_id=em.event_id AND cs.user_id=em.user_id) AS shift_count,
                (SELECT count(*) FROM gift g WHERE g.event_id=em.event_id AND g.created_by=em.user_id) AS recorded_count
            FROM event_member em
            JOIN app_user u ON u.id=em.user_id LEFT JOIN cashier_shift sh ON sh.event_id=em.event_id AND sh.user_id=u.id AND sh.status IN ('OPEN','REVIEW')
            LEFT JOIN station st ON st.id=sh.station_id WHERE em.event_id=? AND (u.display_name ILIKE ? OR u.email ILIKE ?)
            ORDER BY u.display_name,u.id LIMIT ? OFFSET ?
            """,event,"%"+q+"%","%"+q+"%",PAGE_SIZE+1,offset(page)));
        m.addAttribute("q",q);
        m.addAttribute("invites",role.equals("OWNER")?db.rows("SELECT id,email,role FROM staff_invitation WHERE event_id=? AND status='PENDING' AND expires_at>now() ORDER BY id",event):List.of());
        m.addAttribute("stations",db.rows("SELECT * FROM station WHERE event_id=? ORDER BY id",event));return "event/team";
    }
    @PostMapping("/team/ownership")
    public String proposeOwner(@PathVariable long event, @RequestParam long recipient, @RequestParam String password,
                               @RequestParam String reason, Principal principal) {
        ownership.propose(event,uid(principal),recipient,password,reason);
        return "redirect:/events/"+event;
    }
    @PostMapping("/ownership/{transfer}")
    public String decideOwner(@PathVariable long event, @PathVariable long transfer, @RequestParam String action,
                              @RequestParam(required=false) String password, Principal principal) {
        ownership.decide(event,uid(principal),transfer,action,password);
        return "redirect:/events/"+event;
    }
    @PostMapping("/team/add") public String member(@PathVariable long event,@RequestParam String email,@RequestParam String role,Principal p,RedirectAttributes f){return action(event,"/team",f,()->weddings.member(event,uid(p),email,role));}
    @PostMapping("/team/{user}/role")
    public String changeMemberRole(@PathVariable long event,@PathVariable long user,@RequestParam String expected,@RequestParam String role,Principal p,RedirectAttributes f) {
        return action(event,"/team",f,()->weddings.changeMemberRole(event,uid(p),user,expected,role));
    }
    @PostMapping("/team/remove") public String remove(@PathVariable long event,@RequestParam long user,Principal p,RedirectAttributes f){return action(event,"/team",f,()->weddings.removeMember(event,uid(p),user));}
    @PostMapping("/stations") public String station(@PathVariable long event,@RequestParam String name,Principal p,RedirectAttributes f){return action(event,"/team",f,()->weddings.station(event,uid(p),name));}
    private void giftAccess(long event,long user){if(!"CASHIER".equals(access.eventRole(event,user))) access.permission(event,user,"gift.read.all");}
    @PostMapping("/guests/{id}/delete")
    public String deleteGuest(@PathVariable long event, @PathVariable long id, 
                              Principal principal, RedirectAttributes flash) {
        return action(event, "/guests", flash,
                () -> weddings.deleteGuest(event, uid(principal), id));
    }

    @PostMapping("/groups/{id}/rename")
    public String renameGroup(@PathVariable long event, @PathVariable long id, @RequestParam String name, 
                              Principal principal, RedirectAttributes flash) {
        return action(event, "/guests", flash,
                () -> weddings.renameGroup(event, uid(principal), id, name));
    }

    @PostMapping("/groups/{id}/delete")
    public String deleteGroup(@PathVariable long event, @PathVariable long id, 
                              Principal principal, RedirectAttributes flash) {
        return action(event, "/guests", flash,
                () -> weddings.deleteGroup(event, uid(principal), id));
    }

    @PostMapping("/stations/{id}/rename")
    public String renameStation(@PathVariable long event, @PathVariable long id, @RequestParam String name, 
                              Principal principal, RedirectAttributes flash) {
        return action(event, "/team", flash,
                () -> weddings.renameStation(event, uid(principal), id, name));
    }

    @PostMapping("/stations/{id}/delete")
    public String deleteStation(@PathVariable long event, @PathVariable long id, 
                              Principal principal, RedirectAttributes flash) {
        return action(event, "/team", flash,
                () -> weddings.deleteStation(event, uid(principal), id));
    }
    private void filterModel(long event,GiftFilter filter,Long own,Model model){
        model.addAttribute("filter",filter);
        model.addAttribute("states",GiftFilter.STATES);
        model.addAttribute("choices",giftBook.choices(event,own));
        model.addAttribute("giftBase","/events/"+event);
    }

    @GetMapping("/gifts")
    public String gifts(@PathVariable long event,@ModelAttribute GiftFilter filter,@RequestParam(defaultValue="1") int page,
                        Principal principal,Model model){
        String role=init(event,principal,model);
        long user=uid(principal);giftAccess(event,user);
        Long own="CASHIER".equals(role)?user:null;
        filterModel(event,filter,own,model);
        var result=giftBook.directory(event,filter,own,PAGE_SIZE+1,offset(page));
        addPage(model,"gifts",page,result.rows());
        var visible = result.rows().stream().limit(PAGE_SIZE).toList();
        for (String currency : List.of("usd", "khr")) {
            var sum = visible.stream().map(row -> (java.math.BigDecimal)row.get(currency))
                    .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
            model.addAttribute(currency.equals("usd") ? "pageUsd" : "pageKhr", sum);
        }
        model.addAttribute("totals",result.totals());
        return "event/gifts";
    }
    @GetMapping("/gifts/{gift}") public String gift(@PathVariable long event,@PathVariable long gift,Principal p,Model m){String role=init(event,p,m);long user=uid(p);giftAccess(event,user);var g=giftBook.gift(event, gift);if(role.equals("CASHIER")&&((Number)g.get("created_by")).longValue()!=user)throw new org.springframework.security.access.AccessDeniedException("Own gift only");m.addAttribute("gift",g);m.addAttribute("identityKey",UUID.randomUUID());m.addAttribute("identityHistory",db.rows("SELECT * FROM gift_identity_request WHERE event_id=? AND gift_id=? ORDER BY id DESC",event,gift));m.addAttribute("transferAccounts",db.rows("SELECT id,bank_name,currency,account_suffix FROM receiving_account WHERE event_id=? AND verified_by IS NOT NULL AND active ORDER BY bank_name,id",event));m.addAttribute("adjustmentKey",UUID.randomUUID());m.addAttribute("payments",db.rows("SELECT p.*,old.source_id,newer.new_id AS replacement_id,u.display_name AS reviewer,p.decided_at AT TIME ZONE 'Asia/Phnom_Penh' AS decision_local,t.net,t.gift_version,t.posting FROM payment p JOIN adjustment_target t ON t.payment_id=p.id LEFT JOIN payment_replacement old ON old.new_id=p.id LEFT JOIN payment_replacement newer ON newer.source_id=p.id LEFT JOIN app_user u ON u.id=p.verified_by WHERE p.event_id=? AND p.gift_id=? ORDER BY p.id",event,gift));m.addAttribute("items",db.rows("SELECT * FROM gift_item WHERE event_id=? AND gift_id=?",event,gift));m.addAttribute("ledger",db.rows("SELECT l.*,u.display_name AS actor,l.created_at AT TIME ZONE 'Asia/Phnom_Penh' AS posted_local FROM ledger_entry l JOIN payment p ON p.id=l.payment_id LEFT JOIN app_user u ON u.id=l.posted_by WHERE p.gift_id=? AND l.event_id=? ORDER BY l.id",gift,event));m.addAttribute("receipts",db.rows("SELECT version,issued_at FROM gift_receipt WHERE event_id=? AND gift_id=? ORDER BY version DESC",event,gift));m.addAttribute("adjustments", db.rows("""
                SELECT a.id,a.payment_id,a.kind,a.delta,p.currency,a.reason,a.status,a.target_gift_version,a.target_posting,a.target_net,a.evidence_note,a.evidence_image,a.replaces_id,a.decision_reason,t.gift_version,t.posting,EXISTS(SELECT 1 FROM refund_inquiry fi WHERE fi.adjustment_id=a.id AND fi.outcome IS NULL) AS frozen,a.refund_shift_id,a.requested_by,a.execution_reference,u.display_name AS requester,
                       a.created_at AT TIME ZONE 'Asia/Phnom_Penh' AS request_local,a.decided_at AT TIME ZONE 'Asia/Phnom_Penh' AS review_local,
                       a.executed_at AT TIME ZONE 'Asia/Phnom_Penh' AS return_local,payout.display_name AS executor,
                       coalesce(reviewer.display_name,withdrawer.display_name) AS reviewer FROM adjustment a JOIN adjustment_target t ON t.payment_id=a.payment_id LEFT JOIN app_user withdrawer ON withdrawer.id=a.withdrawn_by
                JOIN payment p ON p.id=a.payment_id JOIN app_user u ON u.id=a.requested_by
                LEFT JOIN app_user reviewer ON reviewer.id=a.reviewed_by LEFT JOIN app_user payout ON payout.id=a.executed_by
                WHERE a.event_id=? AND p.gift_id=? ORDER BY a.id DESC
                """,event,gift));
        m.addAttribute("paymentEvidence",Set.of("OWNER","MANAGER","FINANCE").contains(role) ? db.rows("""
                SELECT i.id,i.target_id,i.caption FROM private_image i JOIN payment p ON p.id=i.target_id AND p.event_id=i.event_id
                WHERE i.event_id=? AND p.gift_id=? AND i.kind='PAYMENT' AND i.removed_at IS NULL ORDER BY i.created_at DESC
                """,event,gift) : List.of());
        return "event/gift-detail";}
    @PostMapping("/payments/verify")
    public String verify(@PathVariable long event,@RequestParam long payment,@RequestParam boolean approve,@RequestParam(defaultValue="") String reason,
                         @RequestParam(required=false) Long legacyAccount,Principal p,RedirectAttributes f){
        return action(event,"/approvals",f,()->finance.verify(event,uid(p),payment,approve,reason,legacyAccount));
    }
    @PostMapping("/payments/{payment}/replace")
    public String replaceDigital(@PathVariable long event,@PathVariable long payment,@RequestParam long gift,@RequestParam String method,
            @RequestParam String currency,@RequestParam String amount,@RequestParam String account,@RequestParam String reference,
            @RequestParam String reason,@RequestParam UUID key,Principal p,RedirectAttributes f){
        return action(event,"/gifts/"+gift,f,()->finance.replaceRejected(event,uid(p),gift,payment,DigitalPaymentLine.additional(method,currency,amount,account,reference),key,reason));
    }
    @PostMapping("/adjustments/request")
    public String request(@PathVariable long event,@RequestParam long gift,@RequestParam long payment,
                          @ModelAttribute FinanceService.Proposal proposal,Principal p,RedirectAttributes f){
        return action(event,"/gifts/"+gift,f,()->finance.requestAdjustment(event,uid(p),payment,proposal));
    }
    @PostMapping("/adjustments/revise")
    public String revise(@PathVariable long event,@RequestParam long gift,@RequestParam long id,@RequestParam String revisionReason,
                         @ModelAttribute FinanceService.Proposal proposal,Principal p,RedirectAttributes f){
        return action(event,"/gifts/"+gift,f,()->finance.reviseAdjustment(event,uid(p),id,revisionReason,proposal));
    }
    @PostMapping("/adjustments/review") public String review(@PathVariable long event,@RequestParam long id,@RequestParam boolean approve,@RequestParam(defaultValue="") String reason,Principal p,RedirectAttributes f){return action(event,"/approvals",f,()->finance.reviewAdjustment(event,uid(p),id,approve,reason));}
    @GetMapping("/cash") public String cash(@PathVariable long event,Principal p,Model m){String role=init(event,p,m);long user=uid(p);access.require(event,user,OPERATE);m.addAttribute("stations",db.rows("SELECT * FROM station WHERE event_id=? AND enabled ORDER BY name",event));m.addAttribute("shifts",db.rows("SELECT s.*,detail.recount_requested,detail.closing_custodian,detail.opening_source,provider.display_name AS opening_from_name,detail.station_code_at_open,EXISTS(SELECT 1 FROM shift_recovery r WHERE r.shift_id=s.id AND r.status='PENDING') AS recovery_pending,coalesce(detail.station_name_at_open,st.name) AS station_name,u.display_name FROM cashier_shift_balance s JOIN cashier_shift detail ON detail.id=s.id LEFT JOIN app_user provider ON provider.id=detail.opening_from JOIN station st ON st.id=s.station_id JOIN app_user u ON u.id=s.user_id WHERE s.event_id=? AND (?=false OR s.user_id=?) ORDER BY s.id DESC",event,role.equals("CASHIER"),user));m.addAttribute("usdNotes",BanknoteCount.USD);
        m.addAttribute("khrNotes",BanknoteCount.KHR);
        m.addAttribute("cashCounts",db.rows("""
                SELECT c.*,u.display_name,coalesce(s.station_name_at_open,st.name) AS station_name,
                    c.actual_usd - c.expected_usd AS usd_difference, c.actual_khr - c.expected_khr AS khr_difference,
                    (SELECT string_agg(e.key || ' × ' || e.value, ', ' ORDER BY e.key::int) FROM jsonb_each_text(c.usd_notes) e) AS usd_detail,
                    (SELECT string_agg(e.key || ' × ' || e.value, ', ' ORDER BY e.key::int) FROM jsonb_each_text(c.khr_notes) e) AS khr_detail
                FROM shift_count c JOIN cashier_shift s ON s.id=c.shift_id JOIN station st ON st.id=s.station_id
                JOIN app_user u ON u.id=c.counted_by WHERE c.event_id=? AND (?=false OR s.user_id=?)
                ORDER BY c.counted_at DESC,c.id DESC
                """,event,role.equals("CASHIER"),user));
        m.addAttribute("handovers",db.rows("""
                SELECT h.*,coalesce(c.custodian_id,s.user_id) AS receiver FROM handover h
                LEFT JOIN custody_account c ON c.id=h.destination_account LEFT JOIN cashier_shift s ON s.id=h.destination_shift
                WHERE h.event_id=? AND (?=false OR requested_by=? OR coalesce(c.custodian_id,s.user_id)=?) ORDER BY h.id DESC
                """,event,role.equals("CASHIER"),user,user));
        m.addAttribute("accounts",db.rows("SELECT id,name,custodian_id FROM custody_account WHERE event_id=? ORDER BY name",event));
        m.addAttribute("balances",db.rows("SELECT * FROM custody_balance WHERE event_id=? AND (?=false OR custodian_id=?) ORDER BY name",event,role.equals("CASHIER"),user));
        m.addAttribute("transferShifts",db.rows("SELECT s.id,u.display_name FROM cashier_shift s JOIN app_user u ON s.user_id=u.id WHERE s.event_id=? AND s.status='OPEN' AND s.user_id<>? ORDER BY s.id",event,user));
        m.addAttribute("custodians",db.rows("""
                SELECT u.id,u.display_name FROM app_user u JOIN wedding w ON w.id=?
                WHERE u.enabled AND (u.id=w.owner_id OR EXISTS(SELECT 1 FROM event_member m
                    WHERE m.event_id=w.id AND m.user_id=u.id AND m.role IN ('FINANCE','MANAGER','CASHIER'))) ORDER BY u.display_name
                """,event));
        m.addAttribute("closingCash",db.rows("""
                SELECT c.*,u.display_name AS counter_name,h.display_name AS holder_name FROM final_shift_custody c
                JOIN app_user u ON u.id=c.counted_by JOIN app_user h ON h.id=c.holder_id
                WHERE c.event_id=? AND (? OR c.cashier=? OR c.holder_id=?)
                ORDER BY c.closed_at DESC,c.count_id DESC
                """,event,!role.equals("CASHIER"),user,user));
        m.addAttribute("transferKey",UUID.randomUUID());
        return "event/cash";}
    @PostMapping("/cash/open") public String open(@PathVariable long event,@RequestParam long station,@RequestParam String usd,@RequestParam String khr,@RequestParam(required=false) String openingSource,@RequestParam(required=false) Long suppliedBy,Principal p,RedirectAttributes f){return action(event,"/cash",f,()->finance.open(event,uid(p),station,usd,khr,openingSource,suppliedBy));}
    @PostMapping("/cash/close") public String close(@PathVariable long event,@RequestParam String usd,@RequestParam String khr,@RequestParam(defaultValue="") String reason,@RequestParam(required=false) Long holder,@RequestParam(required=false) String destination,Principal p,RedirectAttributes f){return action(event,"/cash",f,()->finance.close(event,uid(p),usd,khr,reason,holder,destination));}
    @PostMapping("/cash/count-notes")
    public String countNotes(@PathVariable long event,@ModelAttribute BanknoteCount count,
                             @RequestParam(defaultValue="") String reason,@RequestParam(required=false) Long holder,@RequestParam(required=false) String destination,Principal principal,RedirectAttributes flash){
        return action(event,"/cash",flash,()->finance.closeWithNotes(event,uid(principal),count,reason,holder,destination));
    }
    @PostMapping("/cash/counts/{count}/receive")
    public String receiveClosingCash(@PathVariable long event,@PathVariable long count,@RequestParam(defaultValue="false") boolean received,
                                     Principal p,RedirectAttributes flash) {
        return action(event,"/cash",flash,()->finance.acknowledgeClosingCash(event,uid(p),count,received));
    }
    @PostMapping("/cash/counts/{count}/retain")
    public String retainClosingCash(@PathVariable long event,@PathVariable long count,@RequestParam String reason,@RequestParam(defaultValue="false") boolean retained,
                                    Principal p,RedirectAttributes flash) {
        return action(event,"/cash",flash,()->finance.retainClosingCash(event,uid(p),count,reason,retained));
    }
    @PostMapping("/cash/recovery")
    public String recoverShift(@PathVariable long event,@RequestParam long shift,@RequestParam String usd,@RequestParam String khr,
                               @RequestParam String reason,@RequestParam String custodian,Principal p,RedirectAttributes f){
        return action(event,"/cash",f,()->finance.recoverShift(event,uid(p),shift,usd,khr,reason,custodian));
    }
    @PostMapping("/cash/recovery/review")
    public String reviewRecovery(@PathVariable long event,@RequestParam long id,@RequestParam boolean approve,@RequestParam String reason,
                                 Principal p,RedirectAttributes f){
        return action(event,"/approvals",f,()->finance.decideRecovery(event,uid(p),id,approve,reason));
    }
    @PostMapping("/identity/request")
    public String identity(@PathVariable long event,@ModelAttribute GiftIdentityService.Request input,Principal p,RedirectAttributes f){
        return action(event,"/gifts/"+input.gift(),f,()->identities.request(event,uid(p),input));
    }
    @PostMapping("/identity/review")
    public String identityReview(@PathVariable long event,@RequestParam long id,@RequestParam boolean approve,
                                 @RequestParam String reason,Principal p,RedirectAttributes f){
        return action(event,"/approvals",f,()->identities.decide(event,uid(p),id,approve,reason));
    }
    @PostMapping("/adjustments/cancel")
    public String cancelAdjustment(@PathVariable long event,@RequestParam long id,@RequestParam long gift,@RequestParam String reason,
                                   Principal p,RedirectAttributes f){
        return action(event,"/gifts/"+gift,f,()->finance.cancelOutstanding(event,uid(p),id,gift,reason));
    }
    @PostMapping("/adjustments/flag")
    public String flagRefund(@PathVariable long event,@RequestParam long gift,@RequestParam long id,@RequestParam String reason,Principal p,RedirectAttributes f){
        return action(event,"/gifts/"+gift,f,()->finance.flagRefund(event,uid(p),id,reason));
    }
    @PostMapping("/adjustments/resolve")
    public String resolveRefund(@PathVariable long event,@RequestParam long inquiry,@RequestParam String outcome,
                                @RequestParam String reason,Principal p,RedirectAttributes f){
        return action(event,"/approvals",f,()->finance.resolveRefund(event,uid(p),inquiry,outcome,reason));
    }
    @PostMapping("/amendments/request")
    public String amend(@PathVariable long event,@RequestParam long gift,@RequestParam long payment,@RequestParam String direction,
                        @RequestParam String amount,@RequestParam String reason,Principal p,RedirectAttributes f){
        return action(event,"/gifts/"+gift,f,()->finance.requestAmendment(event,uid(p),payment,direction,amount,reason));
    }
    @PostMapping("/amendments/review")
    public String decideAmendment(@PathVariable long event,@RequestParam long id,@RequestParam boolean approve,
                                  @RequestParam String reason,Principal p,RedirectAttributes f){
        return action(event,"/reports",f,()->finance.decideAmendment(event,uid(p),id,approve,reason));
    }
    @PostMapping("/cash/handover")
    public String handover(@PathVariable long event,@RequestParam String currency,@RequestParam String amount,
                           @RequestParam(defaultValue="") String recipient,@RequestParam(required=false) Long sourceAccount,
                           @RequestParam(required=false) Long destinationAccount,@RequestParam(required=false) Long destinationShift,
                           @RequestParam(defaultValue="") String reason,@RequestParam(required=false) UUID key,
                           Principal p,RedirectAttributes f){
        return action(event,"/cash",f,()->custody.request(event,uid(p),sourceAccount,destinationAccount,destinationShift,recipient,currency,amount,reason,key));
    }
    @PostMapping("/cash/accounts")
    public String createAccount(@PathVariable long event,@RequestParam String name,@RequestParam long custodian,Principal p,RedirectAttributes f){
        return action(event,"/cash",f,()->custody.create(event,uid(p),name,custodian));
    }
    @PostMapping("/cash/handover/cancel")
    public String cancelHandover(@PathVariable long event,@RequestParam long id,@RequestParam String reason,Principal p,RedirectAttributes f){
        return action(event,"/cash",f,()->custody.cancel(event,uid(p),id,reason));
    }
    @PostMapping("/cash/handover/acknowledge")
    public String acknowledge(@PathVariable long event,@RequestParam long id,Principal p,RedirectAttributes f){
        return action(event,"/cash",f,()->custody.acknowledge(event,uid(p),id));
    }
    @PostMapping("/cash/handover/review") public String reviewHandover(@PathVariable long event,@RequestParam long id,@RequestParam boolean approve,Principal p,RedirectAttributes f){return action(event,"/approvals",f,()->finance.reviewHandover(event,uid(p),id,approve));}
    @PostMapping("/cash/variance/review") public String reviewShift(@PathVariable long event,@RequestParam long id,@RequestParam(required=false) Long count,@RequestParam(defaultValue="true") boolean approve,@RequestParam(defaultValue="") String reason,Principal p,RedirectAttributes f){return action(event,"/approvals",f,()->finance.reviewShiftCount(event,uid(p),id,count,approve,reason));}
    @GetMapping("/approvals") public String approvals(@PathVariable long event,Principal p,Model m){init(event,p,m);access.require(event,uid(p),"OWNER","MANAGER","FINANCE");m.addAttribute("legacyAccounts",db.rows("SELECT id,bank_name,account_suffix,currency FROM receiving_account WHERE event_id=? AND verified_by IS NOT NULL ORDER BY bank_name,id",event));m.addAttribute("pending",db.rows("SELECT p.*,g.giver_name,g.created_by FROM payment p JOIN gift g ON g.id=p.gift_id WHERE p.event_id=? AND p.status='PENDING' ORDER BY p.id",event));m.addAttribute("adjustments",db.rows("SELECT a.*,p.currency,g.giver_name FROM adjustment a JOIN payment p ON p.id=a.payment_id JOIN gift g ON g.id=p.gift_id WHERE a.event_id=? AND a.status='PENDING' AND a.prior_report_id IS NULL",event));m.addAttribute("authorized",db.rows("SELECT a.id,p.gift_id,p.currency,a.delta FROM adjustment a JOIN payment p ON p.id=a.payment_id WHERE a.event_id=? AND a.status='AUTHORIZED'",event));m.addAttribute("handovers",db.rows("SELECT * FROM handover WHERE event_id=? AND status='PENDING'",event));m.addAttribute("identities",db.rows("SELECT r.*,g.guest_id AS current_guest,c.name AS current_guest_name,t.name AS target_name,g.giver_name AS current_giver,g.side AS current_side,g.group_label AS current_group FROM gift_identity_request r JOIN effective_gift g ON g.id=r.gift_id AND g.event_id=r.event_id JOIN guest c ON c.id=g.guest_id AND c.event_id=r.event_id LEFT JOIN guest t ON t.id=r.target_guest AND t.event_id=r.event_id WHERE r.event_id=? AND r.status='PENDING' ORDER BY r.id DESC",event));m.addAttribute("inquiries",db.rows("SELECT f.*,p.currency,a.delta,p.gift_id FROM refund_inquiry f JOIN adjustment a ON a.id=f.adjustment_id JOIN payment p ON p.id=a.payment_id WHERE f.event_id=? AND f.outcome IS NULL ORDER BY f.id",event));m.addAttribute("recoveries",db.rows("SELECT r.*,s.user_id FROM shift_recovery r JOIN cashier_shift s ON s.id=r.shift_id WHERE r.event_id=? AND r.status='PENDING' ORDER BY r.id",event));m.addAttribute("variances",db.rows("SELECT s.*,u.display_name,(SELECT max(c.id) FROM shift_count c WHERE c.shift_id=s.id) AS count_id FROM cashier_shift s JOIN app_user u ON u.id=s.user_id WHERE s.event_id=? AND s.status='REVIEW' AND NOT s.recount_requested AND NOT EXISTS(SELECT 1 FROM shift_recovery r WHERE r.shift_id=s.id AND r.status='PENDING')",event));return "event/approvals";}
    @GetMapping("/gifts/{gift}/receipts/{version}")
    public String receipt(@PathVariable long event,@PathVariable long gift,@PathVariable int version,Principal p,Model m){
        init(event,p,m);
        m.addAttribute("receipt",receiptVersion(event,gift,version,uid(p)));
        m.addAttribute("pdfAvailable",pdf.available());
        return "event/receipt";
    }

    private Map<String,Object> receiptVersion(long event,long gift,int version,long user){
        String role=access.eventRole(event,user);
        giftAccess(event,user);
        var receipts = db.rows("""
                SELECT r.*,g.station_name_at_receipt,g.station_code_at_receipt,r.version<(SELECT max(s.version) FROM gift_receipt s WHERE s.gift_id=r.gift_id) AS superseded
                FROM gift_receipt r JOIN gift g ON r.gift_id=g.id WHERE r.event_id=? AND r.gift_id=? AND r.version=?
                AND (?=false OR g.created_by=?)
                """,event,gift,version,role.equals("CASHIER"),user);
        if (receipts.isEmpty()) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
        return receipts.getFirst();
    }

    @GetMapping("/gifts/{gift}/receipts/{version}/download")
    public org.springframework.http.ResponseEntity<byte[]> downloadReceipt(@PathVariable long event,@PathVariable long gift,
            @PathVariable int version,@RequestParam(defaultValue="A4") String paper,Principal principal) throws java.io.IOException {
        var receipt=receiptVersion(event,gift,version,uid(principal));
        var bytes=pdf.receipt(receipt,paper);
        long actor=uid(principal);
        receiptVersion(event,gift,version,actor);
        weddings.audit(event,actor,"RECEIPT_DOWNLOADED",ExportAudit.detail("GIFT_RECEIPT","PDF",1,
                Map.of("gift",gift,"version",version,"paper",paper)));
        return org.springframework.http.ResponseEntity.ok()
                .cacheControl(org.springframework.http.CacheControl.noStore().cachePrivate())
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .header("Content-Disposition","attachment; filename=receipt-"+event+"-"+gift+"-v"+version+"-"+paper+".pdf")
                .body(bytes);
    }
    @PostMapping("/adjustments/execute")
    public String execute(@PathVariable long event,@RequestParam long id,@RequestParam long gift,
                          @RequestParam String reference,Principal p,RedirectAttributes f){
        return action(event,"/gifts/"+gift,f,()->finance.executeRefund(event,uid(p),id,reference));
    }
    @PostMapping("/reports/review")
    public String finalReview(@PathVariable long event,@RequestParam(required=false) Long request,@RequestParam(required=false) Long ledgerCutoff,
                              @RequestParam(required=false) Long auditCutoff,Principal p,RedirectAttributes f){
        return action(event,"/reports",f,()->weddings.reviewFinalReport(event,uid(p),request,ledgerCutoff,auditCutoff));
    }
    @GetMapping("/bank/reconciliation.xlsx")
    public void bankWorkbook(@PathVariable long event,Principal p,jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException{
        long actor=uid(p);
        access.require(event,actor,FINANCE);
        access.permission(event,actor,"report.export");
        var workbook=bank.reconciliation(event,actor);
        var output=new java.io.ByteArrayOutputStream();
        WorkbookExport.write(output,workbook.sheets());
        access.require(event,actor,FINANCE);
        access.permission(event,actor,"report.export");
        int rows=workbook.rowCount();
        weddings.audit(event,actor,"REPORT_EXPORTED",ExportAudit.detail("BANK_RECONCILIATION","XLSX",rows,Map.of()));
        response.setHeader("Cache-Control","private, no-store");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition","attachment; filename=bank-reconciliation-"+event+".xlsx");
        output.writeTo(response.getOutputStream());
    }
    @GetMapping("/bank")
    public String bank(@PathVariable long event,Principal p,Model m){
        access.require(event,uid(p),FINANCE);init(event,p,m);
        m.addAttribute("accounts",db.rows("SELECT id,bank_name,account_suffix,currency,active,verified_at,created_by FROM receiving_account WHERE event_id=? ORDER BY id",event));
        m.addAttribute("lines",db.rows("""
                SELECT b.id,b.transaction_date,b.reference,b.currency,b.amount,a.bank_name,a.account_suffix,
                       p.id AS payment_id,p.gift_id FROM bank_statement_line b JOIN receiving_account a ON a.id=b.account_id
                LEFT JOIN payment p ON p.statement_line_id=b.id WHERE b.event_id=? ORDER BY b.id DESC LIMIT 200
                """,event));
        m.addAttribute("health",db.one("""
                SELECT (SELECT count(*) FROM receiving_account WHERE event_id=? AND verified_by IS NOT NULL AND active) verified,
                (SELECT count(*) FROM bank_statement_line b WHERE b.event_id=? AND NOT EXISTS(SELECT 1 FROM payment p WHERE p.statement_line_id=b.id)) unmatched,
                (SELECT coalesce(to_char(max(decided_at) AT TIME ZONE 'Asia/Phnom_Penh','YYYY-MM-DD HH24:MI'),'—') FROM payment WHERE event_id=? AND statement_line_id IS NOT NULL) last_match
                """,event,event,event));
        return "event/bank";
    }
    @PostMapping("/bank/accounts")
    public String addBank(@PathVariable long event,@RequestParam String bankName,@RequestParam String identifier,
                          @RequestParam String currency,Principal p,RedirectAttributes f){
        return action(event,"/bank",f,()->bank.register(event,uid(p),bankName,identifier,currency));
    }
    @PostMapping("/bank/accounts/{id}/verify")
    public String verifyBank(@PathVariable long event,@PathVariable long id,Principal p,RedirectAttributes f){
        return action(event,"/bank",f,()->bank.verifyAccount(event,uid(p),id));
    }
    @PostMapping("/bank/accounts/{id}/disable")
    public String disableBank(@PathVariable long event,@PathVariable long id,Principal p,RedirectAttributes f){
        return action(event,"/bank",f,()->bank.disable(event,uid(p),id));
    }
    @PostMapping("/bank/statement")
    public String statement(@PathVariable long event,@RequestParam long account,@RequestParam String reference,
                            @RequestParam String amount,@RequestParam LocalDate date,Principal p,RedirectAttributes f){
        return action(event,"/bank",f,()->bank.statement(event,uid(p),account,reference,amount,date));
    }
    @GetMapping({"/payments","/ledger"})
    public String journal(@PathVariable long event,@RequestParam(defaultValue="ALL") String currency,
                          @RequestParam(defaultValue="ALL") String method,@RequestParam(defaultValue="ALL") String state,
                          @RequestParam(defaultValue="") String q,@RequestParam(required=false) LocalDate from,
                          @RequestParam(required=false) LocalDate through,@RequestParam(defaultValue="1") int page,
                          @RequestParam(defaultValue="ALL") String kind,@RequestParam(required=false) Long station,
                          @RequestParam(required=false) Long cashier,@RequestParam(required=false) Long sourceId,
                          jakarta.servlet.http.HttpServletRequest request,Principal p,Model m){
        access.require(event,uid(p),FINANCE);
        init(event,p,m);
        boolean ledger=request.getRequestURI().endsWith("/ledger");
        var filter=new GiftBookService.JournalFilter(currency,method,state,q,from,through,page,kind,station,cashier,sourceId);
        m.addAllAttributes(giftBook.choices(event,null));
        m.addAttribute("filter",filter);m.addAttribute("isLedger",ledger);
        m.addAttribute("path","/events/"+event+(ledger?"/ledger":"/payments"));
        addPage(m,"entries",page,giftBook.journal(event,ledger,filter));
        return "event/journal";
    }

    @GetMapping("/reports")
    public String reports(@PathVariable long event,@ModelAttribute GiftFilter filter, Principal principal, Model model) {
        init(event, principal, model);
        access.permission(event,uid(principal),"report.read");
        model.addAttribute("pdfAvailable",pdf.available());
        filterModel(event,filter,null,model);
        var report = giftBook.report(event,filter);
        model.addAttribute("totals", report.totals());
        model.addAttribute("rows", report.methods());
        model.addAttribute("central",db.one("SELECT coalesce(sum(usd),0) AS usd,coalesce(sum(khr),0) AS khr FROM custody_balance WHERE event_id=?",event));
        model.addAttribute("closing",db.one("SELECT * FROM event_closing_balance WHERE event_id=?",event));
        model.addAttribute("finalTarget",weddings.finalTarget(event));
        model.addAttribute("amendments",db.rows("SELECT a.*,p.currency,p.gift_id FROM adjustment a JOIN payment p ON p.id=a.payment_id WHERE a.event_id=? AND a.prior_report_id IS NOT NULL ORDER BY a.id DESC",event));
        model.addAttribute("snapshots",db.rows("SELECT * FROM event_final_report WHERE event_id=? ORDER BY id DESC",event));
        model.addAttribute("rates",db.rows("SELECT r.* FROM event_rate_history r WHERE event_id=? AND NOT EXISTS(SELECT 1 FROM rate_cancellation c WHERE c.rate_id=r.id) ORDER BY effective_at DESC,id DESC",event));
        model.addAttribute("gifts", report.gifts());
        return "event/reports";
    }

    @GetMapping("/reports/csv")
    public void csv(@PathVariable long event,@ModelAttribute GiftFilter filter, Principal principal, jakarta.servlet.http.HttpServletResponse response)
            throws java.io.IOException {
        access.permission(event,uid(principal),"report.export");
        var gifts=giftBook.reportGifts(event,filter);
        access.permission(event,uid(principal),"report.export");
        weddings.audit(event,uid(principal),"REPORT_EXPORTED",ExportAudit.detail("GIFT_BOOK","CSV",gifts.size(),filter));
        response.setHeader("Cache-Control","private, no-store");
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=gift-book-" + event + ".csv");
        var out = response.getWriter();
        out.write("\uFEFFGift,Guest,Side,USD,KHR,Pending,Items,Group,Station,Cashier,Status\n");
        for (var gift : gifts) {
            out.println(gift.get("id") + "," + csvCell(gift.get("giver_name")) + "," + csvCell(gift.get("side"))
                    + "," + gift.get("usd") + "," + gift.get("khr") + "," + gift.get("pending")
                    + "," + csvCell(gift.get("items")) + "," + csvCell(gift.get("group_label")) + "," + csvCell(gift.get("station_name_at_receipt")) + "," + csvCell(gift.get("cashier")) + "," + csvCell(gift.get("financial_status")));
        }
    }
    @GetMapping("/reports/xlsx")
    public void workbook(@PathVariable long event,@ModelAttribute GiftFilter filter,Principal p,jakarta.servlet.http.HttpServletResponse response)throws java.io.IOException{
        long actor=uid(p);access.permission(event,actor,"report.export");
        var report=giftBook.report(event,filter);
        String name=(String)db.one("SELECT name FROM wedding WHERE id=?",event).get("name");
        byte[] data=GiftWorkbook.render(event,name,filter,report);
        access.permission(event,actor,"report.export");
        weddings.audit(event,actor,"REPORT_EXPORTED",ExportAudit.detail("GIFT_BOOK","XLSX",report.gifts().size(),filter));
        response.setHeader("Cache-Control","private, no-store");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition","attachment; filename=gift-book-"+event+".xlsx");
        response.getOutputStream().write(data);
    }

    @GetMapping("/reports/pdf")
    public void pdf(@PathVariable long event,@ModelAttribute GiftFilter filter,Principal p,jakarta.servlet.http.HttpServletResponse response)throws java.io.IOException{
        long actor=uid(p);access.permission(event,actor,"report.export");
        var report=giftBook.report(event,filter);
        byte[] data=pdf.render((String)db.one("SELECT name FROM wedding WHERE id=?",event).get("name"),report,filter.description());
        access.permission(event,actor,"report.export");
        weddings.audit(event,actor,"REPORT_EXPORTED",ExportAudit.detail("GIFT_BOOK","PDF",report.gifts().size(),filter));
        response.setHeader("Cache-Control","private, no-store");
        response.setContentType("application/pdf");response.setContentLength(data.length);
        response.setHeader("Content-Disposition","attachment; filename=gift-book-"+event+".pdf");
        response.getOutputStream().write(data);
    }
    private String csvCell(Object value){String s=Objects.toString(value,"");String t=s.stripLeading();if(!t.isEmpty()&&"=+-@".indexOf(t.charAt(0))>=0||s.startsWith("\t")||s.startsWith("\r")||s.startsWith("\n"))s="'"+s;return "\""+s.replace("\"","\"\"")+"\"";}
}
