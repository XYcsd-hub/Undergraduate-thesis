from core.orm import model

Account = model('Account', 'accounts', {'id': 'long', 'username': 'str', 'passwordHash': 'str', 'name': 'str', 'role': 'str', 'createTime': 'datetime'}, (('username',),), required=('username', 'passwordHash', 'name', 'role'), indexes=(), module=__name__)

AuthSession = model('AuthSession', 'auth_sessions', {'id': 'long', 'accountId': 'long', 'tokenHash': 'str', 'createTime': 'datetime', 'expiresAt': 'datetime', 'revoked': 'bool'}, required=(), indexes=('accountId', 'tokenHash', 'expiresAt'), module=__name__)
