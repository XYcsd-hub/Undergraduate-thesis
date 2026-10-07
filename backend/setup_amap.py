"""Configure this project's AMap credentials in Windows user environment only.

Input is hidden and credentials are never stored in source, .env files, command
arguments, logs, or output. --import-project-key restores the existing project's
public JS key from Git history after it has been verified by the caller.
"""
import argparse
import ctypes
from ctypes import wintypes
from getpass import getpass
import os
from pathlib import Path
import re
import subprocess

KEY_NAME = "UNDERGRADUATE_AMAP_JSAPI_KEY"
CODE_NAME = "UNDERGRADUATE_AMAP_SECURITY_CODE"
ROOT = Path(__file__).resolve().parent.parent


def read_user_value(name):
    import winreg
    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, "Environment") as registry:
            value, _ = winreg.QueryValueEx(registry, name)
            return value.strip() if isinstance(value, str) else ""
    except FileNotFoundError:
        return ""


def validate(value):
    if not re.fullmatch(r"[A-Za-z0-9_-]{8,128}", value):
        raise ValueError("Key 或安全密钥格式不正确，请核对控制台复制的值")
    return value


def save_values(values):
    import winreg
    with winreg.CreateKeyEx(winreg.HKEY_CURRENT_USER, "Environment", 0, winreg.KEY_SET_VALUE) as registry:
        for name, value in values.items():
            winreg.SetValueEx(registry, name, 0, winreg.REG_SZ, validate(value))
            os.environ[name] = value
    # Notify Explorer so subsequently opened terminals inherit the new values.
    try:
        notify = ctypes.WinDLL("user32", use_last_error=True).SendMessageTimeoutW
        notify.argtypes = [wintypes.HWND, wintypes.UINT, wintypes.WPARAM, wintypes.LPARAM,
                           wintypes.UINT, wintypes.UINT, ctypes.POINTER(ctypes.c_size_t)]
        notice = ctypes.create_unicode_buffer("Environment")
        result = ctypes.c_size_t()
        notify(0xFFFF, 0x001A, 0, ctypes.cast(notice, ctypes.c_void_p).value, 2, 1000, ctypes.byref(result))
    except Exception:
        pass  # Backend also reads these user values, so restart remains sufficient.


def import_existing_project_key():
    revisions = subprocess.run(["git", "log", "-32", "--format=%H", "--", "frontend/index.html"],
                               cwd=ROOT, capture_output=True, text=True, encoding="utf-8", check=True)
    value = None
    for revision in revisions.stdout.splitlines():
        if not re.fullmatch(r"[0-9a-fA-F]{40,64}", revision):
            continue
        result = subprocess.run(["git", "show", revision + ":frontend/index.html"], cwd=ROOT,
                                capture_output=True, text=True, encoding="utf-8")
        if result.returncode:
            continue
        keys = set(re.findall(r"[?&]key=([A-Za-z0-9_-]+)", result.stdout))
        if len(keys) == 1:
            value = validate(keys.pop())
            break
    if value is None:
        raise ValueError("原始项目中没有唯一可恢复的 Key，请使用交互配置")
    existing = read_user_value(KEY_NAME)
    if existing and existing != value:
        raise ValueError("本机已经配置不同 Key，拒绝自动覆盖；需要更换时请使用交互配置")
    save_values({KEY_NAME: value})


def main():
    parser = argparse.ArgumentParser(description="在本机安全输入高德配置，不显示或写入凭据文件")
    parser.add_argument("--import-project-key", action="store_true", help="恢复当前项目原先使用的公开 JS API Key")
    args = parser.parse_args()
    if os.name != "nt":
        parser.exit(1, "此工具适用于 Windows；其他系统请设置对应的进程环境变量\n")
    try:
        if args.import_project_key:
            import_existing_project_key()
        else:
            current_key = read_user_value(KEY_NAME) or os.getenv(KEY_NAME, "")
            key = getpass("高德 Web端(JS API) Key（输入不显示；已有配置时回车保留）：").strip() or current_key
            validate(key)
            code = getpass("对应的安全密钥 securityJsCode（输入不显示；回车保留已有配置）：").strip()
            updates = {KEY_NAME: key}
            if code:
                updates[CODE_NAME] = validate(code)
            save_values(updates)
        print("高德 Key 已保存到本机用户环境；不会显示凭据")
        print("安全密钥：" + ("已配置，使用本机后端代理" if read_user_value(CODE_NAME) else "未配置，保留可用旧 Key 的兼容模式"))
        print("请重新启动后端；前端从后端自动读取公开配置，无需填写 .env.local")
    except (ValueError, KeyboardInterrupt) as exc:
        parser.exit(1, (str(exc) or "配置已取消") + "\n")
    except Exception:
        parser.exit(1, "本机高德配置未完成，请检查用户环境写入权限；不会输出凭据或异常原文\n")


if __name__ == "__main__":
    main()
