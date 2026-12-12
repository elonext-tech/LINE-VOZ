"""Check the actual signed APK against a fresh Firebase client configuration."""
import json
import os
from pathlib import Path
import re
import subprocess
import sys


def check(apk, config, tools):
    def run(program, *args):
        return subprocess.check_output([tools / program, *args, apk], text=True)

    package = re.search(r"package: name='([^']+)'", run("aapt", "dump", "badging"))[1]
    if package != 'com.linevoz.com' or config['project_info']['project_id'] != 'itzin-dc8f1':
        raise ValueError('Pacote ou projeto Firebase incorreto')
    client, = [c for c in config['client']
               if c['client_info']['android_client_info']['package_name'] == package]
    resources = run('aapt', 'dump', '--values', 'resources')

    def resource(name):
        match = re.search(r':string/' + name + r': t=[^\n]+\n\s+\(string\d*\) "([^"]+)"', resources)
        if not match:
            raise ValueError('Recurso ausente no APK: ' + name)
        return match[1]

    if resource('google_app_id') != client['client_info']['mobilesdk_app_id']:
        raise ValueError('ID Firebase divergente')
    oauth = client['oauth_client']
    if resource('default_web_client_id') not in [c['client_id'] for c in oauth if c['client_type'] == 3]:
        raise ValueError('Cliente Web OAuth divergente')
    print(package, '• ID Firebase e cliente Web conferidos')
    cert = run('apksigner', 'verify', '--print-certs')
    sha, = re.findall(r'^Signer #\d+ certificate SHA-1 digest: ([a-fA-F0-9]{40})$', cert, re.M)
    print('SHA-1 do APK', ':'.join(re.findall('..', sha.upper())))
    allowed = [c['android_info']['certificate_hash'].replace(':', '').lower()
               for c in oauth if c['client_type'] == 1 and c['android_info']['package_name'] == package]
    if sha.lower() not in allowed:
        raise ValueError('Assinatura ausente do OAuth Android no google-services.json. Distribuição bloqueada.')
    print('Assinatura cadastrada no arquivo. Ainda é necessário validar login em aparelho.')


if __name__ == '__main__':
    try:
        check(Path(sys.argv[1]), json.loads(Path('linevoz-android/app/google-services.json').read_text()),
              Path(os.environ['ANDROID_HOME']) / 'build-tools/34.0.0')
    except (ValueError, KeyError, subprocess.CalledProcessError) as error:
        sys.exit(str(error))
