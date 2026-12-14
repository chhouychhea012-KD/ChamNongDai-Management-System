package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.text.Normalizer;
import java.util.*;

public record GuestSearch(String q,String side,Long group,String stateCode,String sort) {
    public GuestSearch {
        q=q==null?"":Normalizer.normalize(q.strip(),Normalizer.Form.NFC);
        if (q.length() > 160) throw new IllegalArgumentException("Guest search must be 160 characters or fewer");
        side=side==null?"":side;
        stateCode=stateCode==null?"ACTIVE":stateCode;
        sort=sort==null?"NAME":sort;
        if(!side.isEmpty()) Rules.choice(side,"BRIDE","GROOM","SHARED");
        Rules.choice(stateCode,"ALL","ACTIVE","ARCHIVED","ACCEPTED","DECLINED","PENDING","CANCELLED");
        Rules.choice(sort,"NAME","NEWEST","ATTENDANCE");
    }
    public List<Map<String,Object>> records(Store db,long event,boolean contacts,Integer limit,long offset) {
        String ordering=switch(sort){case "NEWEST"->"g.id DESC";case "ATTENDANCE"->"g.attended DESC,g.name,g.id";default->"g.name,g.id";};
        String term="%"+q+"%";
        long selectedGroup=group==null?0:group;
        return db.rows("""
                SELECT g.id,g.name,g.side,g.invited,g.attended,g.attendance_version,gen_random_uuid() attendance_key,g.archived,
                       CASE WHEN ? THEN g.phone END phone,gg.name group_name,coalesce(i.response,'PENDING') invitation_status
                FROM guest g LEFT JOIN guest_group gg ON gg.event_id=g.event_id AND gg.id=g.group_id
                LEFT JOIN personal_invitation i ON i.event_id=g.event_id AND i.guest_id=g.id AND NOT i.revoked
                WHERE g.event_id=? AND (?='' OR g.side=?) AND (?=0 OR g.group_id=?)
                  AND (?='ALL' OR (?='ARCHIVED' AND g.archived) OR
                       (NOT g.archived AND (?='ACTIVE' OR coalesce(i.response,'PENDING')=?)))
                  AND (normalize(g.name) ILIKE ? OR normalize(g.alternate_name) ILIKE ? OR (? AND g.phone LIKE ?) OR ('G-'||g.id)=upper(?))
                ORDER BY """+" "+ordering+" LIMIT ? OFFSET ?",contacts,event,side,side,selectedGroup,selectedGroup,
                stateCode,stateCode,stateCode,stateCode,term,term,contacts,term,q,limit,offset);
    }
}
