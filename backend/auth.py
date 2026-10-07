"""Compatibility imports; identity behavior belongs to modules.accounts."""
from modules.accounts.routes import router
from modules.accounts.dependencies import ph, user_object, bearer_user, current_user, admin_user
from modules.accounts.schemas import Login, Register, AccountCreate, AccountUpdate, PasswordChange
from web.responses import wrap
