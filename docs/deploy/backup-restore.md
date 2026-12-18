# Back up and restore

Your Actual server holds the budgets — back it up as Actual recommends. Extension
sync holds only sealed planning records, but back it up too so devices can
recover them.

## Back up

Run `deploy/tandem-data.py` from a checkout of this repository (`tandem-setup.sh`
does not download the backup script):

```sh title="Back up extension sync data"
deploy/tandem-data.py backup /secure/tandem-backups/tandem-$(date +%Y%m%d)
```

If your Compose stack lives in another directory (such as `./tandem` created by
`tandem-setup.sh`), point the script at it with `TANDEM_ENV_FILE` (path to the
stack's `.env` file) and, if needed, `TANDEM_COMPOSE_PROJECT` (the Docker
Compose project name).

Set `TANDEM_BACKUP_GPG_PASSPHRASE_FILE` to a passphrase file to encrypt the dump
with GPG. Keep the passphrase apart from the backup.

For a nightly backup, run `deploy/tandem-data.py scheduled-backup`. It writes to
`TANDEM_BACKUP_DIRECTORY` and records the last success. `deploy/tandem-data.py
status` fails when the last backup is older than `TANDEM_BACKUP_MAX_AGE_HOURS`
(26 by default), so a monitor can alert on it. Bundled systemd unit templates
for running this on a schedule are in `deploy/systemd/tandem-backup.service` and
`deploy/systemd/tandem-backup.timer`.

Scheduled backups keep the newest 30 dumps in `TANDEM_BACKUP_DIRECTORY` and
delete older ones. Set `TANDEM_BACKUP_KEEP` to keep a different number, or to
`0` to keep every dump. Backups you write with `backup` are never deleted.

A failed backup removes its partial file and leaves the last-success record
unchanged.

## Restore

```sh title="Restore extension sync data"
deploy/tandem-data.py restore /secure/tandem-backups/tandem-20261121
```

Restore checks the dump first, takes a safety backup of the current data, then
restores in a single transaction and restarts the service. The safety backup
does not count as the last successful backup for `status`. If anything fails,
the database is left as it was and the command prints how to return to the
safety backup.

After a restore, each device notices that the service's Merkle hash no longer
matches its own and sends its planning changes again, so edits made after the
backup aren't lost.
