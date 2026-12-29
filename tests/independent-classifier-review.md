# Student Focus selective blocking • independent JVM fixture evidence

Reference source: user-provided v0.4.0 source archive. Candidate GranularClassifier.kt SHA-256: b2c43c5c1bb050499d99ade6ea3849e1361703d3eee443fa7e46f42a29d4d217. These results run the actual Kotlin classifier and policy code with controlled Android node/rectangle stubs (synthetic, not a handset or a live third-party app).

| Fixture family | v0.4.0 baseline | Reviewed candidate |
| --- | ---: | ---: |
| Four package-specific players, ordinary surface controls, visibility, focus, geometry, traversal limits | 25/36 | 36/36 |
| Concurrent rules, positive Home/owner/native toolbar controls, negative contexts and minimal reads | 13/29 | 29/29 |
| Total targeted assertions | 38/65 | 65/65 |

The harness measures intended decisions and, where specified, simulated label-read counts. A failed baseline check is not always a false block; some indicate an unnecessary label read or a missing validation at the classifier boundary. The rate is not the prevalence of bugs or a field reliability estimate.

Static review identified a combined-rule interaction in an intermediate candidate: a selected dedicated Shorts tab could lose its clip match when YouTube Home blocking was also requested. The corrected hash above passed both selected-Shorts-with-Home and independent Home feed controls.

Field notes: the application identifiers are candidate signatures supplied by the project. A changed app layout or deeply nested tree may be left unblocked intentionally. Host fixtures do not model Android window delivery, animation, real GPU hierarchy, OEM accessibility policies or real battery consumption. Test on the exact app/device combinations before calling these rules stable. See the separate phone pilot.
