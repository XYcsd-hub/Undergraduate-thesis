import os
import subprocess
import sys

def test_auth_accounts_and_token_revocation(client, admin_headers):
    assert client.get("/api/auth/me",headers=admin_headers).json()["data"]["username"]=="admin"
    accounts=client.get("/api/accounts",headers=admin_headers).json()["data"]
    assert {a["username"] for a in accounts}=={"admin","user1"}
    assert all("password" not in a and "passwordHash" not in a for a in accounts)
    assert client.post("/api/auth/register",json={"username":"newuser","password":"abcdef"}).json()["success"]
    assert client.post("/api/auth/register",json={"username":"newuser","password":"abcdef"}).json()["success"] is False
    assert client.post("/api/auth/logout",headers=admin_headers).status_code==200
    assert client.get("/api/auth/me",headers=admin_headers).status_code==401

def test_user_capabilities_and_admin_permissions(client,user_headers):
    assert client.get("/api/vehicles",headers=user_headers).status_code==200
    assert client.post("/api/vehicles",headers=user_headers,json={"vehicleNumber":"USER-01"}).json()["success"]
    assert client.get("/api/personnel",headers=user_headers).json()["success"]
    assert client.post("/api/personnel",headers=user_headers,json={"name":"拒绝"}).status_code==403
    assert client.get("/api/batteries",headers=user_headers).status_code==403
    assert client.get("/api/stations",headers=user_headers).status_code==200
    assert client.get("/api/stations/1",headers=user_headers).status_code==403
    assert client.put("/api/violations/1/status",headers=user_headers,params={"status":"RESOLVED"}).status_code==403

def test_missing_required_parameters_keep_wrapped_400_response(client,admin_headers):
    response=client.get("/api/dashboard/time-analysis",headers=admin_headers)
    assert response.status_code==400
    payload=response.json()
    assert payload["success"] is False
    assert payload["message"]=="请求参数错误"
    assert payload["data"] is None and "timestamp" in payload

def test_invalid_legacy_enum_values_keep_wrapped_400_response(client,admin_headers):
    create=client.post("/api/vehicles",headers=admin_headers,json={"vehicleNumber":"BAD-ENUM","status":"UNKNOWN"})
    assert create.status_code==400
    assert create.json()["success"] is False and create.json()["message"]=="请求参数错误"
    query=client.get("/api/vehicles/status/UNKNOWN",headers=admin_headers)
    assert query.status_code==400
    assert query.json()["success"] is False and query.json()["data"] is None

def test_account_password_edits_revoke_sessions_and_roles_are_live(client,admin_headers):
    user_login=client.post("/api/auth/login",json={"username":"user1","password":"123456"}).json()["data"]
    user_token={"Authorization":"Bearer "+user_login["token"]}
    account=next(a for a in client.get("/api/accounts",headers=admin_headers).json()["data"] if a["username"]=="user1")
    edited=client.put(f"/api/accounts/{account['id']}",headers=admin_headers,json={"name":"改名","password":""}).json()
    assert edited["success"] and "passwordHash" not in edited["data"]
    created=client.post("/api/accounts",headers=admin_headers,json={"username":"nohash","password":"abcdef"}).json()
    assert created["success"] and "passwordHash" not in created["data"]
    assert client.get("/api/auth/me",headers=user_token).json()["data"]["name"]=="改名"
    assert client.put(f"/api/accounts/{account['id']}",headers=admin_headers,json={"role":"admin"}).json()["success"]
    assert client.get("/api/accounts",headers=user_token).status_code==200
    assert client.put(f"/api/accounts/{account['id']}",headers=admin_headers,json={"password":"654321"}).json()["success"]
    assert client.get("/api/auth/me",headers=user_token).status_code==401
    assert client.post("/api/auth/login",json={"username":"user1","password":"654321"}).json()["success"]
    assert client.delete("/api/accounts/1",headers=admin_headers).json()["success"] is False

def test_password_change_keeps_current_session_and_revokes_other_sessions(client):
    first=client.post("/api/auth/login",json={"username":"user1","password":"123456"}).json()["data"]["token"]
    second=client.post("/api/auth/login",json={"username":"user1","password":"123456"}).json()["data"]["token"]
    headers={"Authorization":"Bearer "+first}
    changed=client.put("/api/auth/password",headers=headers,json={"oldPassword":"123456","newPassword":"abcdef"})
    assert changed.json()["success"]
    assert client.get("/api/auth/me",headers=headers).status_code==200
    assert client.get("/api/auth/me",headers={"Authorization":"Bearer "+second}).status_code==401
    assert client.post("/api/auth/login",json={"username":"user1","password":"abcdef"}).json()["success"]

def test_default_account_deletion_is_not_reseeded_on_later_start(client,admin_headers):
    user=next(a for a in client.get("/api/accounts",headers=admin_headers).json()["data"] if a["username"]=="user1")
    assert client.delete(f"/api/accounts/{user['id']}",headers=admin_headers).json()["success"]
    from app import initialize_defaults
    initialize_defaults()
    remaining={a["username"] for a in client.get("/api/accounts",headers=admin_headers).json()["data"]}
    assert remaining=={"admin"}

def test_work_order_state_linkage_and_vehicle_history(client,admin_headers):
    headers=admin_headers
    personnel=client.post("/api/personnel",headers=headers,json={"name":"值班人员","operationArea":"东区"}).json()["data"]
    vehicle=client.get("/api/vehicles",headers=headers).json()["data"][0]
    order=client.post("/api/work-orders",headers=headers,json={"vehicleId":vehicle["id"],"vehicleNumber":vehicle["vehicleNumber"],"type":"BATTERY_SWAP"}).json()["data"]
    assert client.post(f"/api/work-orders/{order['id']}/assign",headers=headers,params={"personnelId":personnel["id"]}).json()["data"]["status"]=="ASSIGNED"
    assert client.get(f"/api/personnel/{personnel['id']}",headers=headers).json()["data"]["status"]=="BUSY"
    client.post(f"/api/work-orders/{order['id']}/accept",headers=headers)
    client.post(f"/api/work-orders/{order['id']}/start",headers=headers)
    assert client.post(f"/api/work-orders/{order['id']}/complete",headers=headers,params={"rating":5}).json()["data"]["status"]=="COMPLETED"
    assert client.get(f"/api/personnel/{personnel['id']}",headers=headers).json()["data"]["status"]=="AVAILABLE"
    client.put(f"/api/vehicles/{vehicle['id']}/status",headers=headers,params={"status":"FAULT","reason":"测试"})
    assert client.get(f"/api/vehicles/{vehicle['id']}/history",headers=headers).json()["data"][0]["newStatus"]=="FAULT"
    assert client.get(f"/api/vehicles/{vehicle['id']}",headers=headers).json()["data"]["batteryLevel"]==100

def test_battery_health_geofence_and_dynamic_parking(client,admin_headers):
    h=admin_headers
    battery=client.post("/api/batteries",headers=h,json={"batteryNumber":"BAT-1","totalChargeCycles":100}).json()["data"]
    for _ in range(142): client.post(f"/api/batteries/{battery['id']}/charge-cycle",headers=h)
    assert client.get(f"/api/batteries/{battery['id']}",headers=h).json()["data"]["healthStatus"]=="CRITICAL"
    fence=client.post("/api/geofences",headers=h,json={"name":"禁停圆区","type":"PARKING_FORBIDDEN","centerLatitude":30.0,"centerLongitude":103.0,"radius":100}).json()["data"]
    assert fence["id"]
    assert client.get("/api/geofences/parking-violation",headers=h,params={"latitude":30,"longitude":103}).json()["data"]=="PARKING_FORBIDDEN"
    lot=client.get("/api/parking-lots",headers=h).json()["data"][0]
    client.post("/api/vehicles",headers=h,json={"vehicleNumber":"COUNT-1","parkingLotId":lot["id"]})
    fresh=client.get("/api/parking-lots/"+str(lot["id"]),headers=h).json()["data"]
    assert fresh["occupiedSpaces"]==3  # Two legacy seed vehicles plus the newly created vehicle.

def test_battery_swaps_update_vehicle_station_and_charge_cycle_state(client,admin_headers):
    h=admin_headers
    vehicle=client.get("/api/vehicles",headers=h).json()["data"][0]
    battery=client.post("/api/batteries",headers=h,json={"batteryNumber":"SWAP-1","currentVehicleId":vehicle["id"],"currentVehicleNumber":vehicle["vehicleNumber"]}).json()["data"]
    station=client.post("/api/stations",headers=h,json={"stationName":"测试换电站","totalSlots":4,"totalBatteries":3}).json()["data"]
    moved=client.post(f"/api/batteries/{battery['id']}/swap-to-vehicle",headers=h,params={"vehicleId":vehicle["id"]}).json()["data"]
    assert moved["currentVehicleId"]==vehicle["id"]
    parked=client.post(f"/api/batteries/{battery['id']}/swap-to-station",headers=h,params={"stationId":station["id"]}).json()["data"]
    assert parked["currentVehicleId"] is None and parked["stationId"]==station["id"]
    assert parked["usedChargeCycles"]==1 and parked["healthPercentage"]==99.5
    assert client.get(f"/api/vehicles/{vehicle['id']}",headers=h).json()["data"]["batteryLevel"]==0
    assert client.get(f"/api/stations/{station['id']}",headers=h).json()["data"]["availableBatteries"]==4

def test_dashboard_statistics_keep_legacy_counts_and_labels(client,admin_headers):
    data=client.get("/api/dashboard/stats",headers=admin_headers).json()["data"]
    assert data["totalVehicles"]==2 and data["onlineVehicles"]==2
    assert data["lowBatteryVehicles"]==0 and data["totalBatterySwaps"]==0
    assert data["vehiclesByStatus"]=={"在用":2,"运维":0,"故障":0,"报废":0}

def test_deepseek_error_mapping_and_response_validation(monkeypatch):
    import app as backend
    monkeypatch.setattr(backend,"DEEPSEEK_API_KEY","test-key")
    class R:
        status_code=200
        def json(self):
            return {"choices":[{"finish_reason":"stop","message":{"content":'{"possibleCauses":["原因"],"troubleshootingSteps":[],"solutions":[],"additionalInfo":[]}'}}]}
    monkeypatch.setattr(backend.httpx,"post",lambda *a,**k:R())
    result,error=backend.diagnose("无法启动")
    assert error is None and result["possibleCauses"]==["原因"]
    class TooLong(R):
        def json(self):return {"choices":[{"finish_reason":"length","message":{"content":"{}"}}]}
    monkeypatch.setattr(backend.httpx,"post",lambda *a,**k:TooLong())
    assert backend.diagnose("无法启动")[1]=="AI 诊断结果不完整，请重试"
    assert backend.diagnose("x"*2001)[1]=="故障描述不能超过 2000 字"

def test_deepseek_timeout_status_and_invalid_output(monkeypatch):
    import httpx
    import app as backend
    monkeypatch.setattr(backend,"DEEPSEEK_API_KEY","test-key")
    def timeout(*args,**kwargs):
        assert kwargs["timeout"].connect==10
        assert kwargs["timeout"].read==60
        raise httpx.ReadTimeout("timeout")
    monkeypatch.setattr(backend.httpx,"post",timeout)
    assert backend.diagnose("异响")[1]=="AI 故障诊断请求超时，请稍后重试"
    class Status:
        def __init__(self,code):self.status_code=code
    for code,expected in ((401,"AI 故障诊断鉴权失败，请联系管理员检查服务配置"),(429,"AI 故障诊断请求过于频繁，请稍后重试")):
        monkeypatch.setattr(backend.httpx,"post",lambda *a,code=code,**k:Status(code))
        assert backend.diagnose("异响")[1]==expected
    class Invalid:
        status_code=200
        def json(self):return {"choices":[{"finish_reason":"stop","message":{"content":"not json"}}]}
    monkeypatch.setattr(backend.httpx,"post",lambda *a,**k:Invalid())
    assert backend.diagnose("异响")[1]=="AI 返回结果格式无效，请重试"

def test_all_legacy_business_routes_are_registered():
    from app import app
    api_routes=[r for r in app.routes if getattr(r,"path","").startswith("/api/") and "/auth/" not in r.path and not r.path.startswith("/api/accounts")]
    assert len(api_routes)==116

def test_mysql_test_urls_cannot_select_production_or_unmarked_databases():
    for database in ("undergraduate", "campus_data"):
        environment=os.environ.copy()
        environment["TEST_DATABASE_URL"]=f"mysql+pymysql://tester:secret@localhost:3306/{database}"
        result=subprocess.run([sys.executable,"-c","import db"],capture_output=True,text=True,env=environment)
        assert result.returncode!=0
        assert "名称含 test" in result.stderr
    environment=os.environ.copy()
    environment["TEST_DATABASE_URL"]="mysql+pymysql://tester:secret@localhost:3306/undergraduate_migration_test"
    result=subprocess.run([sys.executable,"-c","import db"],capture_output=True,text=True,env=environment)
    assert result.returncode==0, result.stderr
