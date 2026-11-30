"""Read-only source dump, then restore into a private, portless disposable instance.

Retains the dump, evidence and stopped verification container for review. Never
restores into the source server and never deletes any existing container/volume.
"""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import time
import uuid


def run(args, *, env=None, data=None):
    result = subprocess.run(args, input=data, stdout=subprocess.PIPE,
                            stderr=subprocess.PIPE, env=env)
    if result.returncode:
        # Driver output can contain connection details; retain no raw errors.
        raise RuntimeError(f"{args[0]} {args[1]} failed (exit {result.returncode})")
    return result.stdout


def main():
    root = Path(__file__).resolve().parents[1]
    config = dict(line.split('=', 1) for line in
                  (root / 'deploy/.env').read_text(encoding='utf-8-sig').splitlines()
                  if re.match(r'^[A-Z_][A-Z0-9_]*=', line))
    database = config['WANFO_DB_NAME']
    user = config['WANFO_DB_USER']
    if not re.fullmatch(r'[A-Za-z0-9_]+', database + user):
        raise ValueError('Unexpected database/user identifier')
    source = 'mysql-dev'
    image = json.loads(run(['docker', 'inspect', source]))[0]['Image']
    key = uuid.uuid4().hex
    target = 'wanfo-restore-check-' + key[:12]
    folder = root / '.local/backups' / ('verified-' + key)
    folder.mkdir(parents=True, exist_ok=False)
    env = dict(os.environ, MYSQL_PWD=config['WANFO_DB_PASSWORD'])
    started = time.monotonic()
    dump = run(['docker', 'exec', '-e', 'MYSQL_PWD', source, 'mysqldump',
                '-u' + user, '--single-transaction', '--skip-extended-insert',
                '--hex-blob', '--no-tablespaces', '--set-gtid-purged=OFF',
                '--routines', '--triggers', '--events', '--databases', database], env=env)
    artifact = folder / 'metadata.sql'
    artifact.write_bytes(dump)
    expected = {name: 0 for name in re.findall(rb'^CREATE TABLE `([^`]+)`', dump, re.M)}
    for name in re.findall(rb'^INSERT INTO `([^`]+)` VALUES ', dump, re.M):
        if name not in expected:
            raise RuntimeError('Dump contains an unexpected table')
        expected[name] += 1
    if not expected:
        raise RuntimeError('No tables in metadata dump')
    env['MYSQL_ROOT_PASSWORD'] = uuid.uuid4().hex
    env['MYSQL_PWD'] = env['MYSQL_ROOT_PASSWORD']
    created = False
    try:
        run(['docker', 'run', '--detach', '--pull=never', '--name', target,
             '--label', 'wanfo.acceptance=' + key, '--network', 'none',
             '--memory', '512m', '--memory-swap', '512m',
             '-e', 'MYSQL_ROOT_PASSWORD', image,
             '--innodb-buffer-pool-size=64M', '--performance-schema=OFF',
             '--mysqlx=OFF', '--skip-log-bin'], env=env)
        created = True
        for _ in range(120):
            probe = subprocess.run(['docker', 'exec', '-e', 'MYSQL_PWD', target,
                                    'mysql', '-uroot', '-Nse', 'SELECT 1'],
                                   env=env, stdout=subprocess.DEVNULL,
                                   stderr=subprocess.DEVNULL)
            if probe.returncode == 0:
                break
            time.sleep(1)
        else:
            raise RuntimeError('Isolated restore instance did not become ready')
        run(['docker', 'exec', '-i', '-e', 'MYSQL_PWD', target, 'mysql', '-uroot'],
            env=env, data=dump)
        # Only dump-created identifiers are used; no source queries or mutations.
        count_queries = []
        for name, count in expected.items():
            table = name.decode('utf-8')
            if not re.fullmatch(r'[A-Za-z0-9_]+', table):
                raise RuntimeError('Unexpected table identifier')
            count_queries.append(f"SELECT '{table}',COUNT(*) FROM `{database}`.`{table}`")
        counts = run(['docker', 'exec', '-e', 'MYSQL_PWD', target, 'mysql',
                      '-uroot', '-Nse', ' UNION ALL '.join(count_queries)], env=env)
        actual = {line.split(b'\t')[0]: int(line.split(b'\t')[1])
                  for line in counts.splitlines()}
        if actual != expected:
            raise RuntimeError('Restored table row counts differ from dump')
        restored_dump = run(['docker', 'exec', '-e', 'MYSQL_PWD', target,
                             'mysqldump', '-uroot', '--single-transaction',
                             '--skip-extended-insert', '--hex-blob', '--no-tablespaces',
                             '--set-gtid-purged=OFF', '--no-create-info', '--skip-triggers',
                             database], env=env)
        def data_hash(value):
            inserts = sorted(re.findall(rb'^INSERT INTO .*;$', value, re.M))
            return hashlib.sha256(b'\n'.join(inserts)).hexdigest()
        content_hash = data_hash(dump)
        if data_hash(restored_dump) != content_hash:
            raise RuntimeError('Restored row content differs from backup artifact')
        evidence = {'status': 'PASSED', 'sourceContainer': source,
                    'restoreContainer': target, 'network': 'none', 'publishedPorts': [],
                    'artifact': str(artifact), 'sha256': hashlib.sha256(dump).hexdigest(),
                    'bytes': len(dump), 'tablesVerified': len(expected),
                    'rowsVerified': sum(expected.values()),
                    'rowContentSha256': content_hash,
                    'durationSeconds': round(time.monotonic() - started, 2),
                    'scope': 'All dumped base-table row counts and canonical INSERT content match restored data; '
                             'not a production RPO/RTO or business-accuracy certification.'}
        (folder / 'verification.json').write_text(json.dumps(evidence, ensure_ascii=False, indent=2), encoding='utf-8')
        print(json.dumps(evidence, ensure_ascii=False))
    finally:
        if created:
            inspected = json.loads(run(['docker', 'inspect', target]))[0]
            if inspected['Config'].get('Labels', {}).get('wanfo.acceptance') != key:
                raise RuntimeError('Restore container identity changed; refusing to stop')
            run(['docker', 'stop', target])


if __name__ == '__main__':
    main()
