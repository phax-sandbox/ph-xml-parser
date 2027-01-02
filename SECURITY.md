# Security Policy

## Supported versions

ph-xml-parser is still in the 0.x phase, so security fixes are only provided for the latest minor version line:

| Version | Supported |
| ------- | --------- |
| 0.9.x   | Yes       |
| < 0.9   | No        |

When a new minor version is released, it replaces the previous one as the supported line.

## Reporting a vulnerability

Please do **not** report security vulnerabilities via public GitHub issues, discussions or pull requests.

Report them privately via GitHub instead:
[Report a vulnerability](https://github.com/phax/ph-xml-parser/security/advisories/new)
(tab "Security" of the repository, button "Report a vulnerability").

Please include:

* the affected ph-xml-parser version(s), the API (SAX, DOM or StAX) and the flavour (fast or compact)
* the parser settings used (features, properties, limits), or whether one of the `PhXmlSecure*` presets was used
* a description of the issue and its impact (for example external access, excessive memory or CPU use, a crash)
* steps to reproduce, ideally a minimal document or test case
* any known workaround

You will receive an answer as soon as possible.
After the issue is confirmed and fixed, a release is made and the vulnerability is disclosed via a GitHub Security Advisory.

## Hardening

For untrusted documents use the preconfigured parsers `PhXmlSecureSax`, `PhXmlSecureDom` and `PhXmlSecureStax`: they reject any DOCTYPE by default and never read anything external.
Keep secure processing and the limits on entity expansions, entity sizes, attributes, element depth and name length switched on; they have the JDK defaults.
See the section "Features" of the [README](README.md) for the details.
