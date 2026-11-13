# Maestro UI Tests

APP_ID for baseDebug: `com.anwang.safewallet.dev`

Device language: these flows match zh-CN strings (TEL-AN10). For English locale, use English labels instead.

Run a single test:

```bash
maestro test -e APP_ID=com.anwang.safewallet.dev maestro/onboarding/intro.yaml
```

Run all tests:

```bash
maestro test -e APP_ID=com.anwang.safewallet.dev maestro/
```