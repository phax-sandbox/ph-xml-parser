# Benchmarks 2026-12-09: 50 MB document, 20 MB invoice, more parsers, Saxon and phoxtrot

Follow-up to the [initial report](2026-12-09-initial.md): a large, deeply nested document, a large UBL invoice, more
open source SAX parsers,
a rough W3C well-formedness check of all parsers, and two non-DOM tree models for comparison.

Machine: Apple Silicon laptop (10 cores, 24 GB), Java 21.0.13, JMH 1.37, one fork, 4 warm-up and 5 measurement
iterations of 2 s; SAX with `-Xms2g -Xmx2g`, trees with `-Xms4g -Xmx4g`. Short runs on a laptop: differences below
~10 % are noise; the ± column is the JMH error (99.9 %).

## The document

`nested-50mb` (`BenchData.nested`, fixed seed): a catalogue with two namespaces, departments with sections nested up
to 9 levels deep, items with attributes (some namespaced), mixed content, tags, variants, comments and a few non-ASCII
characters (`é`, `ü`, `í`).

| Size | Elements | Attributes | Text characters | Maximum element depth |
|--:|--:|--:|--:|--:|
| 50.1 MB (52,559,491 bytes, UTF-8) | 1,037,774 | 625,841 | 26,167,952 | 15 |

ph-xml-parser and the JDK parser report identical counts and an identical checksum over names, attribute values and text.

## The tree models

| Name | Model | Parser underneath |
|---|---|---|
| jdk | JDK built-in DOM (deferred node expansion, the default) | JDK |
| jdk-nodefer | JDK DOM without deferred expansion (memory only) | JDK |
| xerces | Apache Xerces 2.12.2 DOM | Xerces |
| saxon | Saxon-HE 13.1 TinyTree (`Configuration.buildDocumentTree`, one configuration for all parses) | JDK SAX |
| phoxtrot | phoxtrot-xdm 0.6.0 XDM tree (`XdmParser`, no locations) | JDK SAX (phoxtrot's own choice) |
| ph-xml-parser-fast | ph-xml-parser fast DOM | ph-xml-parser |
| ph-xml-parser-compact | ph-xml-parser compact DOM | ph-xml-parser |

Saxon and phoxtrot do not have an XML parser of their own: they build their trees from SAX events of the JDK parser.
They are therefore not in the SAX table, only in the tree tables. Their build times include the JDK SAX parse (162 ms
for the 50 MB document, see below).

## SAX, 50 MB document (ms per parse, lower is better)

| JDK | Xerces | Woodstox | ph-xml-parser fast | ph-xml-parser compact |
|--:|--:|--:|--:|--:|
| 162.1 ± 3.4 | 134.1 ± 5.2 | 96.5 ± 3.6 | **73.8** ± 6.1 | 78.4 ± 15.7 |

ph-xml-parser fast is 2.2 times as fast as the JDK parser and 1.3 times as fast as Woodstox (about 680 MB/s).

## Trees, 50 MB document (ms per parse)

| | JDK | Xerces | Saxon | phoxtrot | ph-xml-parser fast | ph-xml-parser compact |
|---|--:|--:|--:|--:|--:|--:|
| build | 254 ± 15 | 192 ± 61 | 303 ± 32 | 257 ± 28 | 115 ± 12 | **107** ± 1 |
| build + traverse | 309 ± 12 | 273 ± 5 | 470 ± 18 | 254 ± 41 | **137** ± 9 | 290 ± 76 |

The compact DOM's traversal is slow and noisy here: a full traversal creates (and caches) one node object per node,
which makes it GC bound. The Saxon traversal goes through the generic `NodeInfo` API (`children ()`, `attributes ()`,
`getStringValue ()`), which creates node and string objects while walking; Saxon's own XPath evaluation is not
measured here.

## Trees, small documents (µs per parse)

Saxon and phoxtrot; the other columns are from the [initial report](2026-12-09-initial.md) (same machine, same day,
3-4 iterations of 1 s).

| Document | JDK build | Saxon build | phoxtrot build | ph-xml-parser fast build | ph-xml-parser compact build |
|---|--:|--:|--:|--:|--:|
| invoice (5 KB) | 21.8 | 30.9 | 31.6 | 11.4 | **10.6** |
| records | 8931 | 12928 | 9607 | 5523 | **5215** |
| prose | 1920 | 3073 | 2070 | **1491** | 1833 |
| attributes | 10609 | 13225 | 12600 | 6278 | **5598** |
| cjk | 4081 | 4997 | 4536 | 3201 | **3134** |

| Document | JDK + traverse | Saxon + traverse | phoxtrot + traverse | ph-xml-parser fast + traverse | ph-xml-parser compact + traverse |
|---|--:|--:|--:|--:|--:|
| invoice | 31.3 | 54.1 | 37.1 | **12.1** | 18.5 |
| records | 14007 | 23546 | 10928 | **6109** | (noisy, GC bound) |
| prose | 2439 | 3930 | 2255 | **2127** | 2398 |
| attributes | 17366 | 19809 | 13293 | **6072** | 11130 |
| cjk | 5442 | 7921 | 5047 | **3196** | 4188 |

## Retained heap (MB per document)

`DomMemoryMain` with `-Xms8g -Xmx8g`: heap growth after full GCs, divided by the number of documents kept alive (as
many as fit in 10 MB of input, at least one). For the 50 MB document the time of the single cold parse is given in
brackets (a rough hint only).

### Directly after parsing

| Document | Size | JDK | JDK (not deferred) | Xerces | Saxon | phoxtrot | ph-xml-parser fast | ph-xml-parser compact |
|---|--:|--:|--:|--:|--:|--:|--:|--:|
| invoice | 0.01 | 0.03 | 0.03 | 0.08 | 0.01 | 0.03 | 0.02 | **0.01** |
| records | 2.00 | 14.47 | 19.11 | 14.26 | 5.52 | 13.49 | 12.80 | **5.05** |
| prose | 2.01 | 3.82 | 3.49 | 3.84 | 2.39 | 3.44 | 3.17 | **2.37** |
| attributes | 2.00 | 13.49 | 17.79 | 13.32 | 8.90 | 13.71 | 15.52 | **3.65** |
| cjk | 2.61 | 5.72 | 8.00 | 5.78 | 3.39 | 6.28 | 5.77 | **2.79** |
| nested-50mb | 50.12 | 228.85 (271 ms) | 291.04 (222 ms) | 226.38 (225 ms) | 114.82 (327 ms) | 218.01 (267 ms) | 206.95 (175 ms) | **108.59** (186 ms) |

### After every node was read once

| Document | Size | JDK | JDK (not deferred) | Xerces | Saxon | phoxtrot | ph-xml-parser fast | ph-xml-parser compact |
|---|--:|--:|--:|--:|--:|--:|--:|--:|
| invoice | 0.01 | 0.05 | 0.03 | 0.08 | **0.01** | 0.03 | 0.02 | 0.02 |
| records | 2.00 | 24.73 | 20.01 | 26.00 | **5.52** | 13.49 | 12.80 | 12.76 |
| prose | 2.01 | 5.17 | 3.65 | 5.35 | **2.39** | 3.44 | 3.17 | 3.13 |
| attributes | 2.00 | 22.10 | 17.79 | 21.73 | **8.90** | 13.71 | 15.52 | 10.36 |
| cjk | 2.61 | 9.52 | 8.00 | 9.93 | **3.40** | 6.28 | 5.77 | 5.15 |
| nested-50mb | 50.12 | 393.57 | 307.65 | 392.01 | **114.89** | 218.01 | 206.95 | 227.85 |

## 20 MB invoice

`invoice-20mb` (`BenchData.largeInvoice`, fixed seed): a UBL invoice in the structure of Peppol BIS Billing 3.0 with
two namespaces, supplier and customer party, about 10,000 detailed invoice lines (quantities, amounts, item
description, identifications with scheme attributes, classification, tax category, optional notes and additional item
properties, price) and the totals: the typical shape of a large business document, shallow and data oriented.

| Size | Elements | Attributes | Text characters | Maximum element depth |
|--:|--:|--:|--:|--:|
| 20.0 MB (20,970,510 bytes, UTF-8) | 400,571 | 88,187 | 5,398,952 | 6 |

ph-xml-parser and the JDK parser report identical counts and an identical checksum. All measurements in one session,
same settings as above.

### SAX (ms per parse)

| JDK | Xerces | Woodstox | Aalto | CelerXML | BFO (2 threads) | BFO (1 thread) | MXParser | ph-xml-parser fast | ph-xml-parser compact |
|--:|--:|--:|--:|--:|--:|--:|--:|--:|--:|
| 55.0 | 50.0 | 46.0 | **20.7** | 21.8 | 508.4 | 73.2 | 45.4 | 24.1 | 24.1 |

ph-xml-parser is 2.3 times as fast as the JDK parser and 1.9 times as fast as Woodstox (about 870 MB/s). Aalto is
14 % faster and CelerXML 10 % faster, with the conformance gaps shown below.

### Trees (ms per parse)

| | JDK | Xerces | Saxon | phoxtrot | ph-xml-parser fast | ph-xml-parser compact |
|---|--:|--:|--:|--:|--:|--:|
| build | 79.2 ± 4.2 | 69.9 ± 3.2 | 96.3 ± 11.0 | 83.0 ± 8.7 | 38.6 ± 20.3 | **31.7** ± 0.3 |
| build + traverse | 90.6 ± 3.3 | 86.7 ± 1.4 | 150.2 ± 2.8 | 80.0 ± 3.4 | **34.2** ± 0.7 | 97.3 ± 12.7 |

The fast DOM's build figure is disturbed (± 20 ms, and lower with traversal than without); its "build + traverse"
figure of 34 ms is the reliable one. The compact DOM's full traversal is again GC bound (one cached node object per
node).

### Retained heap (MB)

| | JDK | JDK (not deferred) | Xerces | Saxon | phoxtrot | ph-xml-parser fast | ph-xml-parser compact |
|---|--:|--:|--:|--:|--:|--:|--:|
| after parsing | 69.46 | 89.63 | 68.38 | **26.64** | 70.84 | 60.81 | 30.06 |
| after a full traversal | 136.38 | 96.78 | 142.96 | **26.95** | 70.85 | 60.81 | 69.38 |

On this document Saxon's TinyTree is smaller than the compact DOM (27 vs 30 MB), unlike the other documents: the
invoice has many short text nodes and attributes, for which the compact DOM's per-node arrays (kind, parent, next
sibling, name and two data ints) cost more than Saxon's representation. Both need less than half of the JDK DOM.

## Other open source SAX parsers

Searched for further publicly available open source Java XML parsers (2026-12-09) and added those with a usable
release:

| Name | Version | Licence | API used | Source |
|---|---|---|---|---|
| aalto | Aalto XML 1.4.0 (FasterXML) | Apache 2.0 | SAX (`com.fasterxml.aalto.sax.SAXParserFactoryImpl`) | Maven Central `com.fasterxml:aalto-xml` |
| celerxml | CelerXML 1.0.3 | BSD-3-Clause | SAX (`com.celerxml.SAXParserFactoryImpl`) | Maven Central `com.celersms:celerxml` |
| bfo, bfo-single | BFO SAX (main branch of 2025-06-25) | Apache 2.0 | SAX (`com.bfo.sax.BFOSAXParserFactory`); "bfo" parses in a second thread (its default), "bfo-single" with `http://bfo.com/sax/features/threads` off | not released: compiled from https://github.com/faceless2/sax and installed locally as `com.bfo:bfo-sax:1.0-main-20250625` |
| mxparser | Plexus MXParser 4.2.2 (XmlPull, the successor of XPP3, used by Maven) | Apache 2.0 | XmlPull, namespace processing on; the benchmark does the same work as the SAX handler with the pull API | Maven Central `org.codehaus.plexus:plexus-xml` |

Not added: kXML2 (XmlPull, last change 2020, not on Maven Central), VTD-XML (GPL, not maintained, no SAX/StAX API),
Piccolo and Crimson (abandoned for about 20 years). Saxon and phoxtrot have no XML parser of their own (see above).

All parsers report the same checksum for all documents, except CelerXML, which rejects the CJK document (Chinese
element names, which are valid XML names: "Name char 560").

### SAX speed (µs per parse)

The first table is one run of all new parsers; the second one runs ph-xml-parser and the two fastest competitors side
by side in one session, to compare them under the same conditions.

| Document | Aalto | CelerXML | BFO (2 threads) | BFO (1 thread) | MXParser |
|---|--:|--:|--:|--:|--:|
| invoice | 9.4 | 15.7 | 175.6 | 22.6 | 14.4 |
| records | 2892 | 2950 | 82798 | 7401 | 6371 |
| prose | 996 | 981 | 11560 | 4376 | 3960 |
| attributes | 3516 | 3316 | 23525 | 9994 | 7492 |
| records UTF-16 | 5461 | 5436 | 79965 | 9469 | 8249 |
| records ISO-8859-1 | 2963 | 3070 | 82675 | 7439 | 6319 |
| nested-50mb | 67092 | 73891 | 1155593 | 173034 | 145149 |

| Document | Woodstox | Aalto | CelerXML | ph-xml-parser fast |
|---|--:|--:|--:|--:|
| invoice | 15.4 | **7.4** | 11.9 | 7.7 |
| records | 4847 | 3151 | **3079** | 3726 |
| prose | 2479 (±3266) | **1189** (±745) | 1582 (±2610) | 1917 (±5826) |
| attributes | 5043 | 3544 | **3478** | 4502 |
| cjk | 2828 | 2717 | rejected | **2658** |
| nested-50mb | 96621 | **65817** | 68415 | 72678 |

The prose figures of this second run were disturbed (huge error margins); the first report has stable prose figures
(ph-xml-parser 1147 µs). BFO's threaded mode is slow in this benchmark because the handler does almost nothing: the
hand-over between the threads costs more than it saves.

### W3C well-formedness check

`W3cWellFormednessMain`: every applicable XML 1.0 (5th edition) test of the W3C suite (xmlts20130923), each parser
non-validating with its default settings. A "valid" or "invalid" document must be accepted, a "not-wf" document must be
rejected. This is a rough check (no output comparison, default settings, external entities as each parser handles
them by default), not the ph-xml-parser conformance harness.

| Parser | well-formed accepted | malformed rejected | runtime exceptions instead of parse errors |
|---|--:|--:|--:|
| JDK | 635 / 957 | 1012 / 1017 | 0 |
| Xerces 2.12.2 | 638 / 957 | 1016 / 1017 | 0 |
| Woodstox 7.3.0 | 639 / 957 | 982 / 1017 | 0 |
| Aalto 1.4.0 | 846 / 957 | 625 / 1017 | 10 |
| CelerXML 1.0.3 | 853 / 957 | 610 / 1017 | 72 |
| BFO SAX (1 thread) | 928 / 957 | 924 / 1017 | 818 |
| MXParser 4.2.2 | 867 / 957 | 517 / 1017 | 24 |
| ph-xml-parser | **957 / 957** | **1017 / 1017** | 0 |

The JDK, Xerces and Woodstox reject about 320 well-formed documents mainly because they use the name character rules
of the 4th edition (the IBM tests P85/P87 and others with 5th edition names, see
[jdk-differences.md](../jdk-differences.md)). BFO SAX signals most errors with runtime exceptions instead of
`SAXParseException` (counted as rejections here).

## Compact DOM with the smaller layout

Later the same day the compact DOM got a smaller array layout (see [the design document](../design.md#compact-dom)):
13 instead of 21 bytes per node (no parent array, no attribute count, name code and character data length share one
array) and indentation white space stored as a code instead of text. Retained heap measured again with all models
(`DomMemoryMain`, `-Xms8g -Xmx8g`; the other columns are unchanged):

| Document | JDK | Xerces | Saxon | phoxtrot | ph-xml-parser fast | compact before | compact now |
|---|--:|--:|--:|--:|--:|--:|--:|
| invoice (5 KB) | 0.03 | 0.08 | 0.01 | 0.03 | 0.02 | 0.01 | **0.01** |
| records | 14.47 | 14.26 | 5.52 | 13.49 | 12.80 | 5.05 | **3.28** |
| prose | 3.82 | 3.84 | 2.39 | 3.44 | 3.17 | 2.37 | **2.20** |
| attributes | 13.49 | 13.32 | 8.90 | 13.71 | 15.52 | 3.65 | **3.16** |
| cjk | 5.72 | 5.78 | 3.39 | 6.28 | 5.77 | 2.79 | **2.30** |
| invoice-20mb | 69.47 | 68.39 | 26.63 | 70.84 | 60.80 | 30.06 | **18.06** |
| nested-50mb | 228.85 | 226.38 | 114.82 | 218.01 | 206.95 | 108.59 | **68.59** |

After every node was read once:

| Document | JDK | Xerces | Saxon | phoxtrot | ph-xml-parser fast | compact before | compact now |
|---|--:|--:|--:|--:|--:|--:|--:|
| records | 24.73 | 26.00 | **5.51** | 13.49 | 12.80 | 12.76 | 9.53 |
| prose | 5.17 | 5.35 | **2.39** | 3.44 | 3.17 | 3.13 | 2.79 |
| attributes | 22.10 | 21.73 | **8.90** | 13.71 | 15.52 | 10.36 | 9.25 |
| cjk | 9.52 | 9.93 | **3.40** | 6.28 | 5.77 | 5.15 | 4.26 |
| invoice-20mb | 136.36 | 143.03 | **26.63** | 70.84 | 60.80 | 69.38 | 48.21 |
| nested-50mb | 392.27 | 391.43 | **114.95** | 218.01 | 206.95 | 227.85 | 164.09 |

JOL deep size of the compact document before navigation: 20 MB invoice 28.06 to 17.78 MB (-37 %), records 5.25 to
3.44 MB (-35 %).

* Before navigation the compact DOM is now the smallest model for every document: a third less than Saxon's TinyTree
  on the 20 MB invoice, 40 % less on the 50 MB document, and 1.7 (prose) to 4.4 (records) times less than the JDK
  DOM.
* After a full traversal it is smaller than the fast DOM on all documents, Saxon's TinyTree stays smallest (it keeps
  no node objects).
* Speed: a first side by side run of the old and the new layout in one session showed the build within 3 % on the
  20 MB invoice and up to 10 % slower on the attribute heavy 2 MB documents, and build plus traversal 12 % faster on
  the 20 MB invoice (less garbage collection). A repeat of that comparison was disturbed by another build on the
  machine; it is still to be repeated.

## Findings

* SAX: ph-xml-parser is 2.2 times as fast as the JDK parser and faster than Xerces, Woodstox, BFO SAX and MXParser on
  every document. Aalto and CelerXML are 10 to 20 % faster on data oriented documents and level on the invoice and
  the CJK document, but both fail a large part of the W3C suite (Aalto accepts 392 and CelerXML 407 malformed
  documents, and both reject more than 100 well-formed ones); see "Other open source SAX parsers" below. Among the
  parsers that implement XML 1.0 correctly, ph-xml-parser is the fastest.
* Building a tree: both ph-xml-parser DOMs build the 50 MB document in less than half the time of the JDK DOM, Saxon and
  phoxtrot. Saxon and phoxtrot are limited by the JDK SAX parser underneath; feeding them from ph-xml-parser's SAX reader would
  remove most of that (not measured).
* Memory before any navigation: the compact DOM is the smallest model, on the 50 MB document slightly below Saxon's
  TinyTree (109 vs 115 MB) and less than half of the JDK DOM (229 MB).
* Memory after a full traversal: Saxon's TinyTree keeps its size, because its API does not promise identity of node
  objects. The compact DOM has to keep every node object it handed out so that `==` works on DOM nodes, and grows to
  the size of the fast DOM (228 vs 207 MB). For full walks the fast DOM is the better choice: as small, and twice as
  fast. See [the design document](../design.md#compact-dom).
* phoxtrot's tree is about the size of the fast DOM; the deferred JDK DOM grows to 394 MB once read.
* 20 MB invoice: SAX 2.3 times the JDK's speed (Aalto 14 % faster); DOM build plus traversal 2.6 times as fast as the
  JDK DOM with the fast DOM; the compact DOM retains 30 MB, less than half of the JDK DOM, Saxon's TinyTree 27 MB.
