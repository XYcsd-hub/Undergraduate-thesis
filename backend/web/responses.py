from core.clock import now

def wrap(data=None, message="操作成功", success=True):
    return {"success": success, "message": message, "data": data,
            "timestamp": now().isoformat() + "+08:00"}
