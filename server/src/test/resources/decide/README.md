# Decision-model responses

`triage-example.json` was built by hand from the response schema at docs.typesafe.ai/api (read
2026-12-18), not recorded from the live API: no key existed when it was written. The stance tests
build their responses in code the same way. On the first live run (`emberdelve-jev.1`), copy
`server/build/jev-probe/stances.json` here and point a test at it; a test that breaks on the real
shape is the point.
