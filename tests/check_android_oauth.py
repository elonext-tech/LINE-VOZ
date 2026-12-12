"""Check the actual signed APK against a fresh Firebase client configuration."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys


# The SHA-1 OAuth list may contain other applications' development keys.
# Historical builds may be inspected but never promoted.
LEGACY_SIGNER = '211167b8695fa858fe0d9090272e2465e5b9f98f15318f3eb638b9e7d73255cf'

SIGNER = 'b6c49a2850650b5e810b27f8e0e1d1fdecf78684f25aaae3a819b1674598c40f'

def check(apk, config, tools, *, historical=False):
    def run(program, *args):
        return subprocess.check_output([tools / program, *args, apk], text=True)

    cert = run('apksigner', 'verify', '--print-certs')
    signer, = re.findall(r'^Signer #\d+ certificate SHA-256 digest: ([a-fA-F0-9]{64})$', cert, re.M)
    print('SHA-256 do certificado', signer)
    badging = run('aapt', 'dump', 'badging')
    package = re.search(r"package: name='([^']+)'", badging)[1]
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
    sha, = re.findall(r'^Signer #\d+ certificate SHA-1 digest: ([a-fA-F0-9]{40})$', cert, re.M)
    print('SHA-1 do APK', ':'.join(re.findall('..', sha.upper())))
    allowed = [c['android_info']['certificate_hash'].replace(':', '').lower()
               for c in oauth if c['client_type'] == 1 and c['android_info']['package_name'] == package]
    if sha.lower() not in allowed:
        raise ValueError('Assinatura ausente do OAuth Android no google-services.json. Distribuição bloqueada.')
    if signer.lower() != (LEGACY_SIGNER if historical else SIGNER):
        raise ValueError('Certificado diferente da identidade esperada. Distribuição bloqueada.')
    print('OAuth e assinatura compatíveis no arquivo. Valide o login em aparelho.')
    return badging


def prepare(apk, badging, revision):
    if not re.fullmatch('[0-9a-f]{40}', revision):
        raise ValueError('Commit inválido')
    code, name = re.search(r"versionCode='(\d+)' versionName='([^']+)'", badging).groups()
    version, suffix = name.split('-')
    if not re.fullmatch(r'\d+\.\d+\.\d+', version) or suffix != revision[:12]:
        raise ValueError('Versão ou commit incorreto')
    if "sdkVersion:'26'" not in badging or 'application-debuggable' in badging or int(code) <= 4:
        raise ValueError('Versão, nível Android ou modo de depuração incorreto')
    if apk.name != 'LineVoz.apk':
        raise ValueError('Nome incorreto')
    digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    notes = 'Acesso por PIN simplificado. Atualizações pelo aplicativo com validação de assinatura.'
    metadata = dict(versionName=version, versionCode=int(code), minSdk=26, sha256=digest, notes=notes)
    apk.with_name('update.json').write_text(json.dumps(metadata, ensure_ascii=False) + '\n')
    apk.with_name('LineVoz.apk.sha256').write_text(digest + '  LineVoz.apk\n')
    print('SHA-256 do APK', digest)


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('apk', type=Path)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--historical', action='store_true', help='Verificar somente a assinatura antiga de teste')
    mode.add_argument('--prepare', metavar='COMMIT', help='Preparar distribuição somente para o commit validado')
    args = parser.parse_args()
    try:
        info = check(args.apk, json.loads(Path('linevoz-android/app/google-services.json').read_text()),
                     Path(os.environ['ANDROID_HOME']) / 'build-tools/34.0.0', historical=args.historical)
        if args.prepare:
            prepare(args.apk, info, args.prepare)
    except (ValueError, KeyError, OSError, subprocess.CalledProcessError) as error:
        sys.exit(str(error))
