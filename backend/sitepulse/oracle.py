"""Read-only view of Oracle Cloud. Requests are signed as Oracle describes: RSA-SHA256 over date, target and host."""

import base64
import re
from email.utils import formatdate
from urllib.parse import quote

import httpx

from .providers import ProviderError


class Oracle:
    def __init__(self, tenancy: str, user: str, fingerprint: str, key: str, region: str, compartment: str = "", client: httpx.Client | None = None):
        self._tenancy, self._key_id, self._pem = tenancy, f"{tenancy}/{user}/{fingerprint}", key
        self._region, self._compartment = region, compartment or tenancy
        self._complete = all((tenancy, user, fingerprint, key, region))
        self._client = client or httpx.Client(timeout=20)

    @property
    def configured(self) -> bool:
        return self._complete

    def _get(self, service: str, path: str) -> list:
        from cryptography.hazmat.primitives import hashes, serialization
        from cryptography.hazmat.primitives.asymmetric import padding

        if not self._complete:
            raise ProviderError("Oracle access is not configured")
        if not re.fullmatch(r"[a-z]{2,}-[a-z]+-\d", self._region):
            raise ProviderError("The Oracle region is not valid")
        host, date = f"{service}.{self._region}.oraclecloud.com", formatdate(usegmt=True)
        try:
            # Hosting settings often store line breaks as \n.
            key = serialization.load_pem_private_key(self._pem.replace("\\n", "\n").encode(), password=None)
        except (ValueError, TypeError) as error:
            raise ProviderError("The Oracle key cannot be read") from error
        text = f"date: {date}\n(request-target): get {path}\nhost: {host}"
        signature = base64.b64encode(key.sign(text.encode(), padding.PKCS1v15(), hashes.SHA256())).decode()
        try:
            response = self._client.get(f"https://{host}{path}", headers={
                "date": date, "authorization": f'Signature version="1",keyId="{self._key_id}",algorithm="rsa-sha256",'
                                               f'headers="date (request-target) host",signature="{signature}"'})
        except httpx.HTTPError as error:
            raise ProviderError("Oracle could not be reached") from error
        if response.status_code in (401, 403, 404):  # Oracle answers 404 when the user may not see something
            raise ProviderError("Oracle refused the request. Check the key and the read permission")
        if response.status_code >= 400:
            raise ProviderError(f"Oracle answered HTTP {response.status_code}")
        return response.json()

    def instances(self) -> list[dict]:
        rows = self._get("iaas", f"/20160918/instances?compartmentId={quote(self._compartment, safe='')}")
        return [{"name": r["displayName"], "status": r["lifecycleState"], "shape": r.get("shape", "")} for r in rows if r["lifecycleState"] != "TERMINATED"]
