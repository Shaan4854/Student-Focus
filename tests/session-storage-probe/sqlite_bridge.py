"""Test-only parameterized SQLite bridge. Database path is an isolated temporary folder."""
import json
import sqlite3
import sys

with sqlite3.connect(sys.argv[1], isolation_level=None) as db:
    for line in sys.stdin:
        try:
            op = json.loads(line)
            q = db.execute(op["sql"], op["args"])
            result = {"rows": q.fetchall(), "lastrowid": q.lastrowid, "count": q.rowcount}
        except Exception as error:
            result = {"error": str(error)}
        print(json.dumps(result), flush=True)
