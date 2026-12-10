# Trust and security

Extension sync is designed so that losing its database discloses no financial
details:

- Planning changes arrive already sealed by the device. The service can't
  decrypt them or tell which record or field one changes.
- Each budget's planning key is shared only in wrapped form: for end-to-end
  encrypted budgets, it is wrapped with the budget's Actual encryption key
  (which never leaves members' devices); for unencrypted budgets, it is wrapped
  with a separate planning recovery key that you enter on each device.
- Every request must carry an Actual session token. The service asks your Actual
  server which budgets that session can open, so a budget id alone grants nothing.
- Each change sets one field and carries a timestamp, so concurrent edits to
  different fields both survive and the newest edit of a field wins.

The service can still see budget ids, how many changes each budget holds, their
sizes and timestamps.
Keep it on the same host or network as Actual and behind HTTPS.
