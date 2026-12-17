"""Run after starting the application. Creates two test snapshots in the local DB.
Usage: python scripts/smoke_test.py [http://localhost:5173]
"""
import json
import sys
import urllib.error
import urllib.request

BASE = (sys.argv[1] if len(sys.argv)>1 else "http://localhost:5173").rstrip("/")+"/api"

def request(path, data=None, raw=False):
    req=urllib.request.Request(BASE+path, data=None if data is None else json.dumps(data).encode(),
                               headers={"Content-Type":"application/json"})
    with urllib.request.urlopen(req, timeout=30) as response:
        value=response.read().decode()
        return value if raw else json.loads(value)

assert request("/health")["status"]=="ok"
model=request("/examples/refund")
report=request("/verify",model)
assert report["complete"] and len(report["findings"])==3
assert report["findings"][0]["type"]=="CROSS_LAYER_BLOCK"
old=request("/versions",{"title":"Smoke test - baseline","model":model})
fixed=request("/examples/healthy")
new=request("/versions",{"title":"Smoke test - repaired","model":fixed})
assert not new["report"]["findings"]
versions=request("/versions")
baseline=next(v for v in versions if v["id"]==old["id"])
assert baseline["findings"]==3 and baseline["witnessSteps"]==6
assert request("/versions/"+old["id"])["title"]=="Smoke test - baseline"
diff=request("/compare?baseline="+old["id"]+"&candidate="+new["id"])
assert len(diff["resolved"])==3 and not diff["introduced"] and diff["conclusive"]
f=report["findings"][0]
code=request("/regression-test",{"model":model,**{k:f[k] for k in ("initial","type","node","detail","rules")}},True)
assert "class GeneratedRegressionTest" in code
bad=dict(model,start="unknown")
try:
    request("/verify",bad)
    raise AssertionError("Invalid model accepted")
except urllib.error.HTTPError as error:
    assert error.code==400
print("PASS: health, verification, normalized history, snapshot retrieval, version comparison, regression export, invalid input.")
