"""Exercise invitation rotation and immediate role changes through authenticated browser forms."""
import re
from bs4 import BeautifulSoup


def exercise_members(base,owner,recipient,outsider,post,form,scalar,workspace,wid,event):
    email="reception@example.test"
    user=scalar("SELECT id FROM app_user WHERE email=%s",email)
    def shown_code(response):
        field=BeautifulSoup(response.content,"html.parser").select_one("code.text-break")
        assert field
        code=field.get_text(strip=True)
        assert re.fullmatch(r"[A-Za-z0-9_-]{43}",code)
        return code

    code=shown_code(form(owner,workspace+"/invite",dict(email=email,role="MEMBER")))
    invite=scalar("SELECT id FROM workspace_invite WHERE workspace_id=%s AND email=%s",wid,email)
    respond="/workspaces/invitations/"+str(invite)
    rotate=workspace+f"/invitations/{invite}/reissue"
    assert code not in recipient.get(base+"/workspaces").text
    assert code not in owner.get(base+workspace).text
    assert post(outsider,respond,dict(accept="true",code=code)).status_code==400
    replacement=shown_code(form(owner,rotate,{}))
    assert code!=replacement and post(recipient,respond,dict(accept="true",code=code)).status_code==400
    assert post(recipient,respond,dict(accept="true")).status_code==400
    form(recipient,respond,dict(accept="true",code=replacement))
    assert recipient.get(base+workspace).status_code==200
    assert recipient.get(base+event).status_code==403
    assert post(recipient,workspace+"/member",dict(member=user,action="MAKE_ADMIN")).status_code==403
    form(owner,workspace+"/member",dict(member=user,action="MAKE_ADMIN"))
    assert scalar("SELECT role FROM workspace_member WHERE workspace_id=%s AND user_id=%s",wid,user)=="ADMIN"
    assert recipient.get(base+event+"/reports").status_code==403
    form(owner,event+"/team/add",dict(email=email,role="FINANCE"))
    assert recipient.get(base+event+"/reports").status_code==200
    team=BeautifulSoup(owner.get(base+event+"/team").content,"html.parser")
    role_form=team.select_one(f"form[action='{event}/team/{user}/role']")
    assert role_form and role_form.select_one("input[name='expected']")["value"]=="FINANCE"
    form(owner,role_form["action"],dict(expected="FINANCE",role="VIEWER"))
    assert recipient.get(base+event+"/reports").status_code==403
    form(owner,workspace+"/member",dict(member=user,action="MAKE_MEMBER"))
    form(owner,workspace+"/member",dict(member=user,action="REMOVE"))
    assert recipient.get(base+workspace).status_code==403 and recipient.get(base+event).status_code==200
    form(owner,event+"/team/remove",dict(user=user))
    assert recipient.get(base+event).status_code==403
    print("PASS verified workspace invitation rotation, owner-only roles, event isolation and immediate access revocation",flush=True)
