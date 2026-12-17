# ph-xml-parser benchmark report

## Environment

| Key | Value |
|---|---|
| Tool | ph-xml-parser-bench test |
| Java | Test JDK 21 |

## Settings

| Key | Value |
|---|---|
| Preset | quick |
| JVM arguments | -Xms2g -Xmx2g |

## `/data/invoice.xml`

2.00 MiB, encoding UTF-8, no DOCTYPE

### SAX

| Implementation | Version | Time/parse | Error | MiB/s | vs fastest | vs JDK | Alloc/parse | Counts |
|---|---|---:|---:|---:|---:|---:|---:|---|
| jdk | JDK 21 | 4.00 ms | ±1.0 % | 500.0 | 4705.88x | 1.00x | 120.56 KiB | ok |
| ph-xml-parser-fast | 0.1.0 | 2.00 ms | - | 1000.0 | 2352.94x | 0.50x | 2.00 KiB | ok |
| aalto | 1.4.0 | error | - | - | - | - | - | - |
| woodstox | 7.3.0 | 850 ns | ±1.5 % | 2352941.2 | 1.00x | 0.00x | - | MISMATCH |
| bfo | - | not-available | - | - | - | - | - | - |

### DOM / tree

| Implementation | Version | Time/parse | Error | MiB/s | vs fastest | vs JDK | Alloc/parse | Retained heap | Counts |
|---|---|---:|---:|---:|---:|---:|---:|---:|---|
| ph-xml-parser-compact | 0.1.0 | 6.50 ms | ±1.5 % | 307.7 | 1.00x | - | - | 3.00 MiB | ok |

### Problems

- sax:aalto: error: WFCException: "quoted" <tag> & more
- sax:woodstox: counts differ from sax:jdk: 100 elements, 19 attributes, 5000 text characters instead of 100 elements, 20 attributes, 5000 text characters
- sax:bfo: not available: Not on the class path

## `/data/broken | file.xml`

10 B, encoding unknown

