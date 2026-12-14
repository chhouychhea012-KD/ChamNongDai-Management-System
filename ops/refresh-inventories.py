from collections import Counter
from pathlib import Path
import re
import sys
root=Path(__file__).resolve().parents[1]
docs=root/'docs'
src=root/'src/main/java/com/assignment/chamnongdai'
spec=(docs/'PRODUCT-SPEC-v2.md').read_text(encoding='utf8').splitlines()
modules={}
rows=[]
for i,line in enumerate(spec,1):
    m=re.match(r'^#### (M\d\d) — (.+?) — ',line)
    if m: modules[m[1]]=m[2]
    m=re.match(r'^\| (M\d\d)-F(\d\d) \| (.*?) \|$',line)
    if m: rows.append((m[1],m[2],m[3],i))
references=[
'PublicController; PlatformService; platform.py','SecurityConfig; IdentityService; SecondFactorService; PlatformWorkflowTest; SecondFactorTest',
'IdentityService; PublicController; DashboardController; platform.py','AdminController; PlatformService; platform.py',
'Access; EventRoleService; EventRoleController','WorkspaceService; WorkspaceController; LegacyUpgradeTest; planning.py',
'DashboardController; DashboardService; CeremonyService; planning.py','WeddingService; WorkspaceService; CeremonyService; workflow.py',
'CeremonyService; WorkspaceService; planning.py','CeremonyService; PrivateImageService; planning.py','WeddingService; ReadinessWorkflowTest; DatabaseWorkflowTest; workflow.py',
'WeddingService; CeremonyService; planning.py; workflow.py','GuestDirectoryService; WeddingService; guest_portal.py',
'GuestDirectoryService; GuestOperationsTest','GuestTransferService; GuestWorkbook; GuestWorkbookTest; guest_portal.py',
'InvitationService; InvitationQr; GuestOperationsTest; guest_portal.py','InvitationService; GuestOperationsTest; guest_portal.py',
'GuestDirectoryService; GuestOperationsTest; guest_portal.py','SeatingService; GuestOperationsTest; guest_portal.py',
'FinanceService; GiftInput; DatabaseWorkflowTest; workflow.py','GiftBookService; EventController; workflow.py',
'ItemInventoryService; FinanceService; PrivateImageService','FinanceService; GiftBookService; browser.py',
'FamilyHistoryService; planning.py','FamilyHistoryService; planning.py','FinanceService; BankService; PrivateImageService; DatabaseWorkflowTest',
'Rules; WeddingService; FinanceService; DatabaseWorkflowTest; workflow.py','FinanceService; GiftBookService; DatabaseWorkflowTest; LegacyUpgradeTest',
'BankService; FinanceService; DatabaseWorkflowTest','WeddingService; FinanceService; CeremonyService; workflow.py',
'FinanceService; DatabaseWorkflowTest; workflow.py','CustodyService; FinanceService; DatabaseWorkflowTest',
'FinanceService; CustodyService; DatabaseWorkflowTest; workflow.py','FinanceService; DatabaseWorkflowTest; workflow.py',
'PlanningService; planning.py','PlanningService; PrivateImageService; planning.py','PlanningService; PrivateImageService; planning.py',
'PlanningService; CeremonyService; PrivateImageService; planning.py','ReviewInboxController; FinanceService; CustodyService; EventController; DatabaseWorkflowTest',
'NotificationService; NoticeDeliveryService; PlanningService; planning.py','AnalyticsService; GiftBookService; EventController; workflow.py',
'OperationsReportService; OperationsReportTest; GiftBookService; ReportPdf; WorkbookExport; WorkspaceProductTest; ReportExportTest; workflow.py','WeddingService; FinanceService; DatabaseWorkflowTest; workflow.py',
'WeddingService; EventController; AdminController; workflow.py','AdminController; PlatformService; platform.py',
'PlatformService; CeremonyService; WeddingService','SecurityConfig; Access; PrivateImageService; PaperIntakeService; PaperIntakeTest; LegacyUpgradeTest; run.py; production.py',
'BillingService; BillingWorkflowTest; platform.py']
# Rows with incomplete implementation or insufficient feature-wide evidence retain IN_PROGRESS.
# Only list full tested outcomes; a related passing test does not certify every clause of a row.
tested={
2:[4],5:[],6:[2],7:[],8:[4],9:[1],13:[],15:[4],16:[],17:[3],19:[4],20:[5,7],
22:[],23:[],24:[],25:[],26:[7],27:[5],28:[2],29:[],30:[5],31:[3],32:[2,5],
33:[1,4,5],34:[2,5,6],35:[3],36:[3],37:[6],38:[],40:[],42:[3],43:[4],44:[3],47:[],48:[]}
external={1:[],2:[],29:[5,6,7],48:[5]}
not_started={}
implemented={1:[1,2,3,4],2:[1,2,3,5],3:[1,2],4:[1,2],6:[1,3],7:[1,2,3,4,6],8:[1,2],
9:[2,4],10:[1,2],11:[3,4,5,6],12:[1,2],20:[1,2,3,4],21:[1,2,3,4,5,6],
22:[1,2],23:[2,3,6],24:[1,2,3,4,5,6,7],25:[1,2,3,4,5,6],26:[1,2],27:[1,2],28:[1,3],29:[1,2],
30:[1],31:[1,2],32:[1,3],34:[1],35:[1,4,5],36:[1,2,5,7],37:[1,2,3,4],38:[2,4],39:[1,6],40:[5,7],42:[4],44:[1],45:[1],46:[1]}
# Full workflow assertions from the platform, financial and readiness suites.
for module,features in {
    1:[4],2:[4,5,9,10],3:[3],4:[3,5,6,7],6:[5,6],7:[3],11:[4,5,6],
    21:[2,4],23:[4],26:[3,7],27:[2,3,5],30:[3,5],31:[4,7],32:[4],
    33:[2,3],34:[3,4,8],38:[4],42:[6],43:[6],45:[5,7,8],48:[1,6]
}.items():
    tested[module]=set(tested.get(module,[]))|set(features)
for module,features in {
    1:[5,6,8],2:[8],3:[4,5,6],4:[4],5:[2,7],6:[4,7],8:[5],9:[6],
    10:[4],12:[4],20:[8,9],22:[3,4,5,6],23:[1,5],26:[5,8],27:[4,6],28:[4,6],29:[3,4],
    30:[1,2,4,6],31:[5],32:[7],33:[6],34:[7],37:[5,7],40:[1,3],41:[5,7],42:[7,8],
    43:[1,2],45:[2,3,4],46:[8],47:[6,9],48:[2,3,4]
}.items():
    implemented[module]=set(implemented.get(module,[]))|set(features)
implemented[29]=set(implemented[29])-{2}
implemented[22]=set(implemented[22])-{1}
implemented[2]=set(implemented[2])-{3}
guest_states={m[1]:m[2] for m in re.finditer(r'^\| (M\d+-F\d+) \| (IMPLEMENTED|IN_PROGRESS|TESTED) \|',
    (docs/'GUEST-COVERAGE.md').read_text(encoding='utf8'),re.M)}
feature_status=lambda n,f: 'BLOCKED_EXTERNAL' if f in external.get(n,[]) else 'NOT_STARTED' if f in not_started.get(n,[]) else 'TESTED' if f in tested.get(n,[]) else 'IMPLEMENTED' if f in implemented.get(n,[]) else 'IN_PROGRESS'
reviewed_limits={
 "M26-F03":"Migrated payments without an account snapshot follow an explicit legacy review path.",
 "M29-F03":"Account matches are enforced on new payments. Legacy deposits with no recoverable account retain their original review path.",
 "M03-F02":"Phone changes do not have an independent verification step.",
 "M03-F04":"Per-user date, number and accessibility options are open.",

 
 
 "M46-F08":"The settings reset and inherited settings history do not cover every requested case."}
overrides={"M07-F03":"IMPLEMENTED","M45-F08":"IMPLEMENTED","M31-F01":"TESTED", "M31-F05":"TESTED", "M33-F06":"IMPLEMENTED", "M01-F07":"IMPLEMENTED", "M08-F07":"IMPLEMENTED", "M45-F01":"IMPLEMENTED", "M07-F05":"IMPLEMENTED", "M20-F02":"TESTED", "M20-F04":"TESTED", "M20-F06":"TESTED",
           "M28-F07":"TESTED", "M43-F07":"IMPLEMENTED", "M15-F02":"IMPLEMENTED", "M44-F03":"TESTED",
           "M03-F06":"TESTED", "M20-F01":"IMPLEMENTED", "M20-F08":"IMPLEMENTED", "M21-F01":"TESTED",
           "M21-F03":"TESTED", "M22-F01":"IMPLEMENTED", "M22-F02":"TESTED", "M22-F03":"TESTED", "M22-F04":"TESTED",
           "M28-F03":"TESTED", "M26-F01":"TESTED", "M29-F04":"TESTED", "M35-F02":"IMPLEMENTED", "M35-F06":"IMPLEMENTED", "M36-F04":"TESTED",
           "M45-F06":"TESTED", "M45-F07":"TESTED", "M47-F06":"TESTED", "M48-F07":"IMPLEMENTED"}
# Coverage confirmed by the restricted executable and focused domain suites.
for key in ("M02-F03", "M02-F06", "M02-F07", "M05-F01", "M05-F03", "M05-F04", "M06-F05",
            "M12-F05", "M22-F05", "M31-F02", "M33-F03", "M34-F01", "M34-F04", "M48-F02"):
    overrides[key] = "TESTED"
for key in ("M40-F03", "M40-F07", "M42-F08", "M46-F01", "M47-F01"):
    overrides[key] = "TESTED"
reviewed_limits["M39-F03"] = ("Budgets and expenses support named sequential and parallel review with immutable "
                              "policy snapshots. Other approval types retain their domain-specific rules.")
paths={p.stem:p for p in src.rglob('*.java')}
for p in (root/'src/test').rglob('*'):
    if p.is_file() and p.suffix in ('.java','.py'): paths[p.name if p.suffix=='.py' else p.stem]=p
migration_sets=[
 "20,23","1,20,21","20,21,23","1,20,23,70,72","1,6,70","3,7","3,41,52","1,3,43,44,57",
 "3,45,57","3,42","43,44,53","1,7,50","1,30,31,34","1,31,33,34","30,33,34","30,32,33,34,60,60_1",
 "30,33,34","1,30,32,34,60_2","30,66","1,10,16,55","1,15,61,64","1,40,42,45,61,64","11,45,61,62",
 "4,40,46,56","4,46,56","10,13,16,42","1,10,43,63","1,10,16","13,60_1,64","1,7,43,63","1,2,14,62,65","1,12",
 "1,2,10,14,62,65","10,14,16,17,61","4,47,54,58","4,42,47,54,58","4,41,42,54","4,41,42,52",
 "1,4,12,14,17,55,61","4,5,46,51","1,2,10,15,61","10,11,40,48,61","10,14,44,53","1,3,49",
 "1,20,23,70,72","3,7,23,43,45,54","1,42,48,55","22,24,71"]
for module, additions in {
    2: "LoginSessions; LoginSessionsTest; LoginSessionFilter; RequestLimitsTest; platform.py",
    5: "RoleDirectoryController; RouteSecurityTest; route_permissions.py", 6: "WorkspaceProductTest",
    12: "WorkspaceProductTest", 20: "GiftCaptureController", 22: "ItemCustodyTest; item_custody.py",
    31: "ShiftReceiptController", 33: "PrivateImageService", 34: "AdjustmentVersionTest",
    35: "PlanningReviewsTest", 36: "PlanningReviewsTest", 39: "PlanningReviewsTest",
    40: "NoticeRecoveryTest", 42: "ExportAudit", 46: "BrandingController; route_permissions.py",
    47: "TenantRouteGuard; RouteSecurityTest; route_permissions.py", 48: "PlanEntitlementsTest"
}.items():
    references[module-1] += "; " + additions
for module, additions in {
    5: "76", 6: "75", 12: "74,75", 22: "74", 31: "81", 33: "79", 34: "77",
    35: "78", 36: "78", 39: "77,78", 40: "84", 42: "82", 46: "83", 47: "76,79", 48: "80"
}.items():
    migration_sets[module-1] += "," + additions
scenario_groups=[
 [2,55],[3,4,5],[4,44],[5,6],[5,6,7,8,59],[1,6,49],[7,8,42,55],[1,9,37,38,39],
 [9,55],[9,13,44],[9,37],[5,7,15,58],[10,12],[10,11,12],[11,45],[13,44,52],[12,13],
 [10,12,13],[14,55],[12,16,17,18,19,22,23,25,56],[7,17,42,43],[25,41,44],[13,41,55],
 [6,49],[6,49],[19,20,21,29],[17,18,24],[17,19,23,26,46,47],[20,21,52,53],[15,16,57],
 [15,16,33,34,35,36,58],[31,32,35],[33,34,35,36],[27,28,29,30,40],[50],[50],[44,50],
 [51],[20,27,29,35,36,40,50],[48,60],[8,42,43,57],[41,42,43,45,59],[37,38,39,40],
 [26,45,46],[2,5,52,54,60],[24,52,55],[44,45,46,47,56,58,59,60],[52,53,54]
]
def refs(n):
    names=references[n-1].split('; ')
    return ', '.join('['+name+'](../'+paths[name].relative_to(root).as_posix()+')' if name in paths else name for name in names)
out=['# Feature traceability','',
     'Results and execution commands appear in [release verification](RELEASE-VERIFICATION.md). The [60 acceptance scenarios](V2-ACCEPTANCE.md) and [module register](IMPLEMENTATION-STATUS.md) list the remaining checks.', '',
     'The numbered requirement links open the exact source line in the supplied specification. TESTED marks the stated result where current tests exercise it. IMPLEMENTED identifies working source whose full acceptance is still to be confirmed. BLOCKED_EXTERNAL identifies provider-dependent requirements. IN_PROGRESS includes partial implementations and features with remaining acceptance evidence. The source and suite links at the beginning of each module identify where to inspect its coverage.','']
feature_counts = Counter()
changes = Counter()
baseline_open = set()
evidence = {}
remaining = []
for report in sorted((docs/'acceptance').glob('M*.md')):
    for lineno, raw in enumerate(report.read_text(encoding='utf8').splitlines(), 1):
        if not re.match(r'^\| M\d\d-F\d\d', raw):
            continue
        fields = [field.strip() for field in raw.strip('|').split('|')]
        if len(fields) != 3 or fields[1] not in {'TESTED','IMPLEMENTED','IN_PROGRESS'} or not fields[2]:
            raise ValueError(f'Invalid acceptance entry at {report.name}:{lineno}')
        key, result, note = fields
        if key in evidence:
            raise ValueError(f'Duplicate acceptance entry for {key}')
        evidence[key] = (result, f'acceptance/{report.name}#L{lineno}', note)
for mod,title in modules.items():
    n=int(mod[1:])
    migrations=[]
    for number in migration_sets[n-1].split(','):
        matches=list((root/'src/main/resources/db/migration').glob('V'+number+'__*.sql'))
        if matches:migrations.append('[V'+number.replace('_','.')+'](../'+matches[0].relative_to(root).as_posix()+')')
    out+=['## '+mod+' '+title,'',refs(n)+'.','', 'Schema migrations '+', '.join(migrations)+'.','', 'Related acceptance scenarios '+', '.join('AT-'+str(i).zfill(3) for i in scenario_groups[n-1])+'. See the [scenario results](V2-ACCEPTANCE.md).','' ,'| Requirement | Outcome required | Status |','|---|---|---|']
    for item,num,desc,line in rows:
        if item!=mod:continue
        label=desc
        key=mod+'-F'+num
        state=overrides.get(key,guest_states.get(key,feature_status(n,int(num))))
        if key in reviewed_limits:
            state='IN_PROGRESS'
            if key not in evidence:
                label+=' **Open:** '+reviewed_limits[key]
        if state in ('IMPLEMENTED', 'IN_PROGRESS'):
            baseline_open.add(key)
        if key in evidence:
            new_state, link, note = evidence[key]
            changes[state, new_state] += 1
            state = new_state
            label += f' [Acceptance evidence]({link})'
            if state != 'TESTED':
                remaining.append((key,state,link,note))
        feature_counts[state] += 1
        out.append(f'| [{key}](PRODUCT-SPEC-v2.md#L{line}) | {label} | {state} |')
    out+=['']
unexpected = evidence.keys() - baseline_open
if unexpected:
    raise ValueError('Unexpected acceptance entries: '+', '.join(sorted(unexpected)))
missing = baseline_open - evidence.keys()
if '--check-acceptance' in sys.argv and (missing or len(baseline_open) != 217):
    raise ValueError(f'Expected 217 baseline entries, found {len(baseline_open)}. Missing evidence for '+', '.join(sorted(missing)))
(docs/'FEATURE-TRACEABILITY.md').write_text('\n'.join(out),encoding='utf8')
print('Baseline to current outcomes:', sorted(changes.items()), 'Unreviewed:', len(missing))
if not missing:
    followup=['# Acceptance results for the 217 open requirements','',
              'The [supplied handout](PRODUCT-SPEC-v2.md) defines 335 numbered requirements spanning 48 modules. '
              'This pass revisits the 149 with implementation recorded and the 68 previously partial. '
              'The four requirements already blocked on a bank or billing provider are listed in the '
              '[provider and venue checklist](acceptance/PROVIDER-AND-VENUE.md).','',
              '| Starting status | Reassessed | Accepted | Implemented with acceptance open | Partial |',
              '|---|---:|---:|---:|---:|']
    for status,count in [('IMPLEMENTED',149),('IN_PROGRESS',68)]:
        followup.append(f"| {status} | {count} | {changes[status,'TESTED']} | {changes[status,'IMPLEMENTED']} | {changes[status,'IN_PROGRESS']} |")
    followup+=['','## Feature-level evidence','']
    for report in sorted((docs/'acceptance').glob('M*.md')):
        followup.append(f'- [{report.stem}](acceptance/{report.name})')
    followup+=['','## Remaining work from this pass','',
               '| Requirement | Current status | Verified behavior and remaining work |','|---|---|---|']
    for key,state,link,note in remaining:
        followup.append(f'| [{key}]({link}) | {state} | {note} |')
    followup+=['','The [complete feature register](FEATURE-TRACEABILITY.md) includes the other 118 requirements. '
               'The [scenario register](V2-ACCEPTANCE.md) uses a separate set of 60 scenario IDs.','']
    (docs/'ACCEPTANCE-FOLLOWUP.md').write_text('\n'.join(followup),encoding='utf8')
status_path = docs/'IMPLEMENTATION-STATUS.md'
summary = (f"The release implements features across all {len(modules)} areas. Of {len(rows)} numbered features, "
           f"{feature_counts['TESTED']} have feature-level test evidence, {feature_counts['IMPLEMENTED']} have "
           f"implementation recorded, {feature_counts['IN_PROGRESS']} are partially implemented or still need "
           f"acceptance evidence, and {feature_counts['BLOCKED_EXTERNAL']} require an external payment provider. "
           "These counts describe individual requirements. Test suites and scenarios use separate counts.")
status_path.write_text(re.sub(r'^The release implements features across all .*$', summary,
                              status_path.read_text(encoding='utf8'), count=1, flags=re.M), encoding='utf8')
def route_boundary(route, controller):
    if route == '/images/platform-logo':
        return 'Public published logo'
    if route in ('/admin/roles', '/admin/permissions', '/admin/settings') or route.startswith('/admin/settings/'):
        return 'Super Administrator'
    if route.startswith('/admin'):
        return 'Platform administrator'
    if route.startswith('/events/{'):
        return 'Event membership and operation permission'
    if route.startswith('/workspaces/{'):
        return 'Workspace membership and operation permission'
    if route.startswith('/invite/'):
        return 'Invitation token'
    if route == '/shared-receipt':
        return 'Public form and scoped receipt code'
    if controller == 'PublicController':
        return 'Public'
    return 'Signed-in account and operation permission'

routes = [
    '# MVC route inventory', '',
    'The application serves Spring MVC pages, forms and file downloads. Each POST uses Spring Security CSRF protection. '
    'The boundary column lists the first access requirement. Ownership, delegated grants, event state and independent '
    'review are enforced by the operation. See [permission boundaries](PERMISSION-MATRIX.md).', '',
    '| Method | Route | Controller | Access boundary |', '|---|---|---|---|',
    '| POST | `/login` | SecurityConfig | Credentials |',
    '| POST | `/logout` | SecurityConfig | Session logout |'
]
for path in sorted((src/'controller').glob('*.java')):
    java=path.read_text(encoding='utf8')
    prefix=re.search(r'@RequestMapping\("([^"]+)"\)\s*public class',java)
    prefix=prefix[1] if prefix else ''
    for match in re.finditer(r'@(Get|Post)Mapping(?:\(([^)]*)\))?',java):
        values=re.findall(r'"([^"]*)"',re.split(r',\s*(?:produces|consumes|params|headers)\s*=',match[2] or '')[0]) or ['']
        for value in values:
            route=((prefix+value) or '/').replace(chr(92)*2,chr(92))
            routes.append(f'| {match[1].upper()} | `{route}` | [{path.stem}](../{path.relative_to(root).as_posix()}) | {route_boundary(route,path.stem)} |')
(docs/'ROUTES.md').write_text('\n'.join(routes)+'\n',encoding='utf8')
migrations=sorted((root/'src/main/resources/db/migration').glob('*.sql'),key=lambda p:tuple(map(int,p.stem.split('__')[0][1:].split('_'))))
erd=['# Database structure','','The Flyway SQL defines column types, constraints, indexes, triggers, views and backfills. Apply the migrations in numeric order. Existing event IDs and original currency postings retain their identity during the workspace migration.','',
'| Area | Relationships |','|---|---|','| Tenancy | Account → workspace → wedding. Workspace affiliation and event membership are separate relationships. |',
'| Gift recording | Wedding → guest → gift → payment → ledger entry. A gift can also contain items. Original payment currency and FX rate travel with every signed posting. |',
'| Cash | Station → shift → cash movement. Transfers link source and destination movements. Cash counts and reviews form separate history. |',
'| Planning | Event → vendor, budget revisions, expenses and tasks. Approved expenses own their payment records. |',
'| Family history | Workspace → family contact → historical/outgoing record. Manual guest links require the contact and event to belong to the same workspace. |',
'| Commercial | Workspace → subscription and invoice. Each confirmed platform payment references its own invoice. |','',
'| Migration | Tables introduced |','|---|---|']
for m in migrations:
    tables=re.findall(r'CREATE TABLE\s+(?:IF NOT EXISTS\s+)?(\w+)',m.read_text(encoding='utf8'),re.I)
    erd.append(f"| [{m.name}](../{m.relative_to(root).as_posix()}) | {', '.join(tables) if tables else 'See view, constraint or data changes in SQL.'} |")
(docs/'DATABASE-ERD.md').write_text('\n'.join(erd)+'\n',encoding='utf8')
print('Features',len(rows),'modules',len(modules),'migrations',len(migrations),'routes',len(routes)-6)
