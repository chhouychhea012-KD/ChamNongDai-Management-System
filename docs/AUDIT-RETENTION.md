# Audit retention and investigation

The application retains the event, platform and workspace journals for the lifetime of the installation. Account closure preserves financial and audit references. The runtime database role may insert and read journal records. Database triggers reject edits or deletions. Database owners and backup administrators are privileged and require separate operational oversight.

The deployment owner decides the retention period for encrypted backups, stores encryption keys separately, and records the approved schedule and restore rehearsal. An approved legal hold also applies to backup expiration. A shorter live audit-retention period requires a separately authorized maintenance procedure, impact assessment for referenced financial records, and a verified backup. The application has no automatic audit purge.

An authorized reviewer can open Audit anomalies in the event or platform audit directory. Five failed sign-ins for one known account in fifteen minutes, three sensitive changes to one platform account in an hour, and twenty exports by one actor in one scope in an hour produce investigation signals. Counts reflect recorded actions and are recalculated on read. Follow the underlying records by actor, target and time. Review the request correlation ID with the restricted server logs. The anomaly view reads the journal and does not change source transactions.

Structured proposal values and outcomes are recorded prospectively. Older entries retain their original evidence. Missing values appear as “Not recorded.” A background action without an HTTP request may have no request correlation ID. Delegated platform audit readers see operational metadata; the super administrator can also read recorded change values and reasons.
