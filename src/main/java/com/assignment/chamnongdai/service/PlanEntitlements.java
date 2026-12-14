package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.util.Collection;
import java.util.List;

public final class PlanEntitlements {
    public static final List<String> CATALOG=List.of("invitations","seating","planning","history");
    private PlanEntitlements() {}

    static List<String> decode(String encoded) {
        if(encoded==null) return CATALOG;
        return encoded.isEmpty()?List.of():List.of(encoded.split(","));
    }
    static String encode(Collection<String> choices) {
        if(!CATALOG.containsAll(choices)) throw new IllegalArgumentException("Choose a supported plan feature.");
        return String.join(",",CATALOG.stream().filter(choices::contains).toList());
    }

    static List<String> effective(Store db,long space) {
        var data=db.rows("""
            SELECT CASE WHEN p.optional_features IS NULL THEN NULL
                 WHEN s.status IN ('ACTIVE','TRIAL') AND (s.ends_at IS NULL OR s.ends_at>now())
                 THEN array_to_string(p.optional_features,',') ELSE '' END AS included
            FROM workspace_subscription s JOIN plan_version p ON p.id=s.plan_id WHERE s.workspace_id=?
            """,space);
        return data.isEmpty()?CATALOG:decode((String)data.getFirst().get("included"));
    }

    static void event(Store db,long event,String feature) {
        if(!eventEnabled(db,event,feature)) throw unavailable();
    }
    static String exportAction(Store db,long event,String feature,String action) {
        return action+(eventEnabled(db,event,feature)?"_EXPORTED":"_HISTORY_DOWNLOADED");
    }
    private static boolean eventEnabled(Store db,long event,String feature) {
        var space=(Long)db.one("SELECT workspace_id FROM wedding WHERE id=?",event).get("workspace_id");
        return space==null || enabled(db,space,feature);
    }
    static void workspace(Store db,long space,String feature) {
        if(!enabled(db,space,feature)) throw unavailable();
    }
    private static boolean enabled(Store db,long space,String feature) {
        // Billing takes this same row lock before activating or cancelling a subscription.
        db.one("SELECT id FROM workspace WHERE id=? FOR UPDATE",space);
        return effective(db,space).contains(feature);
    }
    private static IllegalArgumentException unavailable() {
        return new IllegalArgumentException("The workspace plan does not include new changes in this module. Existing records remain readable.");
    }
}
