"""In-memory authenticators for the disposable deployment fixture's two privileged users."""
import base64
import hashlib
import hmac
import struct
import time
from urllib.parse import urlsplit

from bs4 import BeautifulSoup


def totp(secret,step):
    digest=hmac.new(base64.b32decode(secret),struct.pack(">Q",step),hashlib.sha1).digest()
    offset=digest[-1]&15
    return f"{(int.from_bytes(digest[offset:offset+4],'big') & 0x7fffffff)%1_000_000:06d}"


class PrivilegedMfa:
    def __init__(self,base):
        self.base=base
        self.accounts={}

    def post(self,session,page,path,data):
        token=BeautifulSoup(page.content,"html.parser").select_one('input[name="_csrf"]')["value"]
        result=session.post(self.base+path,data={**data,"_csrf":token},timeout=10)
        assert result.status_code==200,(path,result.status_code)
        return result

    def complete(self,session,name,password,response):
        assert urlsplit(response.url).path=="/account/mfa","Privileged session did not require MFA"
        assert urlsplit(session.get(self.base+"/admin",timeout=10).url).path=="/account/mfa"
        if name not in self.accounts:
            setup=self.post(session,response,"/account/mfa/begin",dict(password=password))
            seed=BeautifulSoup(setup.content,"html.parser").select_one('form[action$="/enroll"] code').get_text(strip=True)
            step=int(time.time())//30
            recovery=self.post(session,setup,"/account/mfa/enroll",dict(code=totp(seed,step)))
            codes=[c.get_text(strip=True) for c in BeautifulSoup(recovery.content,"html.parser").select("li code")]
            assert codes,"Enrollment did not return recovery codes"
            self.accounts[name]=dict(seed=seed,step=step,codes=codes)
            assert urlsplit(session.get(self.base+"/admin",timeout=10).url).path=="/admin"
            self.post(session,recovery,"/logout",{})
            response=self.post(session,session.get(self.base+"/login",timeout=10),"/login",dict(username=name+"@example.test",password=password))
            assert urlsplit(response.url).path=="/account/mfa"
            rejected=self.post(session,response,"/account/mfa/challenge",dict(code="invalid"))
            assert urlsplit(rejected.url).path=="/account/mfa"
            assert urlsplit(session.get(self.base+"/admin",timeout=10).url).path=="/account/mfa"
            # Enrollment consumes its TOTP. Use the next actual time slot for the first challenge.
            time.sleep(max(0,(step+1)*30-time.time()+0.15))
        account=self.accounts[name]
        step=int(time.time())//30
        if step>account["step"]:
            code=totp(account["seed"],step)
            account["step"]=step
        else:
            code=account["codes"].pop()
        passed=self.post(session,response,"/account/mfa/challenge",dict(code=code))
        assert urlsplit(passed.url).path=="/admin","Privileged challenge did not complete"
        return passed
