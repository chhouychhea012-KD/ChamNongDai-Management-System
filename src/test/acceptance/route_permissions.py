"""Exercise role management, effective grants and ordinary invalid form values in the local fixture."""
from bs4 import BeautifulSoup
import struct
import zlib
import re
import requests


def verify_permissions(base, login, post, form, scalar, event, event_id, owner, admin, outsider):
    platform_owner = login("superadmin")
    for page, scope, expected in [
        ("roles", "PLATFORM", {"CLIENT", "ADMIN", "SUPER_ADMIN"}),
        ("permissions", "EVENT", {"gift.read.all", "report.read", "report.export"}),
    ]:
        path = "/admin/" + page
        assert admin.get(base + path).status_code == 403
        result = platform_owner.get(base + path, params={"scope": scope}, timeout=10)
        assert result.status_code == 200
        codes = BeautifulSoup(result.content, "html.parser").select("main table code")
        assert {cell.get_text(strip=True) for cell in codes} == expected
        assert platform_owner.get(base + path, params={"scope": "unknown"}).status_code == 400

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    logo = (bytes.fromhex("89504e470d0a1a0a") + chunk(b"IHDR", struct.pack(">2I5B", 1, 1, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(bytes([0, 18, 76, 54]))) + chunk(b"IEND", b""))
    settings = "/admin/settings"
    assert post(admin, settings, {"key": "palette", "value": "forest"}).status_code == 403
    assert post(platform_owner, settings, {"key": "palette", "value": "#ffffff"}).status_code == 400
    assert post(platform_owner, settings, {"key": "palette", "reset": "true"}).status_code == 400
    form(platform_owner, settings, {"key": "palette", "value": "forest"})
    form(platform_owner, settings, {"key": "stationery", "value": "ruled"})
    upload = post(platform_owner, settings + "/logo", {}, files={"file": ("mark.png", logo, "image/png")})
    assert upload.ok
    public_home = BeautifulSoup(requests.get(base + "/", timeout=10).content, "html.parser")
    assert public_home.body["data-palette"] == "forest"
    assert public_home.select_one("header img[src$='/images/platform-logo']")
    stylesheet = outsider.get(base + "/css/branding.css", timeout=10)
    colors = re.findall(r"body\[data-palette=\"(?:rose|forest|indigo|charcoal)\"\]\s*\{ --rose: #(\w{6}); --rose-dark: #(\w{6})", stylesheet.text)
    assert len(colors) == 4
    for color in (code for pair in colors for code in pair):
        srgb = [int(color[i:i+2], 16) / 255 for i in (0, 2, 4)]
        linear = [v / 12.92 if v <= .04045 else ((v + .055) / 1.055) ** 2.4 for v in srgb]
        luminance = sum(value * weight for value, weight in zip(linear, (.2126, .7152, .0722)))
        assert 1.05 / (luminance + .05) >= 4.5
    published = requests.get(base + "/images/platform-logo", timeout=10)
    assert published.ok and published.headers["Content-Type"] == "image/png"
    assert post(platform_owner, settings + "/logo/reset", {}).status_code == 400
    form(platform_owner, settings + "/logo/reset", {"confirmed": "true"})
    assert outsider.get(base + "/images/platform-logo").status_code == 404
    form(platform_owner, settings, {"key": "palette", "value": "original"})
    print("PASS public branding | Super Admin published and removed a decoded logo; allowed palette and stationery reached pages, invalid colors and ordinary admin changes denied", flush=True)

    workspace = scalar("SELECT workspace_id FROM wedding WHERE id=%s", event_id)
    directory = f"/workspaces/{workspace}/roles"
    assert owner.get(base + directory).status_code == 200
    assert outsider.get(base + directory).status_code == 403
    viewer = login("viewer")
    form(owner, event + "/team/add", {"email": "viewer@example.test", "role": "VIEWER"})
    member = scalar("SELECT id FROM app_user WHERE email='viewer@example.test'")
    roles = event + "/roles"
    assert owner.get(base + event + "/team/roles").url.endswith(roles)
    assert viewer.get(base + roles).status_code == 403
    assert viewer.get(base + event + "/reports").status_code == 403

    form(owner, roles, {"name": "Gift book review", "grants": "gift.read.all"})
    original = scalar("SELECT id FROM event_read_role WHERE event_id=%s AND name=%s", event_id, "Gift book review")
    form(owner, roles + "/copy", {"sourceRole": original, "name": "Family review"})
    copied = scalar("SELECT id FROM event_read_role WHERE event_id=%s AND name=%s", event_id, "Family review")
    form(owner, roles + "/assign", {"member": member, "role": copied})
    assert viewer.get(base + event + "/gifts").status_code == 200
    assert viewer.get(base + event + "/reports").status_code == 403
    preview = owner.get(base + roles, params={"member": member, "module": "GIFTS"})
    assert preview.status_code == 200
    row = BeautifulSoup(preview.content, "html.parser").select_one("main tbody tr")
    assert row and "Allowed" in row.get_text(" ", strip=True)
    assert post(owner, roles, {"id": copied, "name": "Family review", "grants": "unknown"}).status_code == 403
    form(owner, roles + "/assign", {"member": member})
    assert viewer.get(base + event + "/gifts").status_code == 403
    assert owner.get(base + roles, params={"module": "unknown"}).status_code == 400
    assert owner.get(base + event + "/reports/catalog", params={"report": "unknown"}).status_code == 400
    assert owner.get(base + event + "/gifts", params={"page": 0}).status_code == 400
    assert owner.get(base + "/events/0/roles").status_code == 400
    print("PASS protected role catalog, workspace directory, scoped role copy, effective grant preview, immediate revocation and invalid inputs", flush=True)
