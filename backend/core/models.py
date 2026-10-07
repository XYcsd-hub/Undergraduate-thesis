from core.orm import model

SystemSetting = model('SystemSetting', 'app_settings', {'id': 'long', 'settingKey': 'str', 'settingValue': 'str'}, (('settingKey',),), required=(), indexes=(), module=__name__)
