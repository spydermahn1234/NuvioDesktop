# Prove It

Nick, 27 Dec 2026: he builds faster than he can test. So Nuvio tests itself while it is used, and only what needs eyes is left.

1. Nuvio writes a `(Prove)` line in `nuvio.log` when something really happened (`core/prove/Prove.kt`): `saw library.added Portishead`,
   or `wrong discover.back held at 61s, now at 0s`. It looks at the outcome, not at the key press.
2. `Prove.java` reads the log with the rules of `proofs.txt` and marks `TESTING.md`:
   - **Proved:** `- [x] check (date): proved by the log, why`
   - **Broken:** `- [ ] **BROKEN** check (date time): the log says why`
   - **Used:** nothing is marked. The page asks whether it looked right.
3. The page (`D:\NuvioBuild\prove.html`) shows all of this, and faults that no check asks about: lost keys, failed songs, slow starts.

`build.cmd` runs it after each pull, `D:\NuvioBuild\prove.cmd` at any time, `prove.cmd look` without marking anything.
It makes one commit on Spyder that touches `TESTING.md` alone. When the push fails, nothing is changed.

## A rule for a new check

With each new feature: say what happened with `Prove.saw`/`wrong` where the outcome is known, and add a rule to `proofs.txt`. The words
are explained at its top. `check` is the beginning of the line in `TESTING.md`: change both together.

- Never tick by a key press, a page that opened, or code that ran. Ask: could this line be there while the feature is broken?
- Anything about looks, smoothness, sound or lights gets `only used`.
- `since` is when the feature reached the PC. A Nuvio built from an older commit is left out by itself when its log names the commit.
- No name of a film or series in a `(Prove)` line.
- After a change here: `java scripts/prove/Prove.java --self-test`, then `prove.cmd look` with the real log.
