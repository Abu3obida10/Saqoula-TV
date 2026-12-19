# DAX TV

- `docs/data/dax_tv.json` — 0 channels, 9 endpoints
- com.dax.tv payload DEX protected (MainActivity/SplashActivity/SecurityGuard code stripped). channels.json/Category.json/urls.json are base64 binary encrypted (not AES-CBC; decryptXor unreadable).
- xstrea.json is plaintext: 3 Xtream servers; usernames/passwords omitted.
- hosts: iptv.1stv.xyz:88, 92.119.165.177:8857
- endpoints: go8knm.optikl.ink/live/{channels,Category,urls,xstrea,security1,egy_config,otf_config,redirect,announcement_dialog}.json, api.php?action=, like/config2.json, def11.ycnapi.com/api, app.otf-tv.com/otf/authV3.php
