# ph-xml-parser

A JAXP compliant XML 1.0 and 1.1 parser in pure Java 21 - SAX, DOM and StAX, in a **fast** and a **compact** (memory saving)
flavour, with no runtime dependencies.

> **Feature complete, not yet 1.0.**
> The JAXP, SAX, DOM and StAX APIs are those of the standards.
> The project's own API (settings, property and feature names, `PhXml*` classes) and the module layout may still change before 1.0.

Status:
* Passes **all 2,272 applicable tests** of the W3C XML Conformance Test Suite (xmlts20130923), XML 1.1 and
  Namespaces 1.1 included, in all eight modes: SAX and StAX, each in the fast and compact flavour, non-validating and
  validating (with DTD validity constraints), including the canonical output comparisons.
  Not applicable: 313 tests only for editions 1 to 4 of XML 1.0.
* Faster than the JDK's built-in parser, Apache Xerces, Woodstox, BFO SAX and MXParser on all benchmark documents
  (SAX: 1.35 to 2.3 times the JDK's speed; DOM with traversal: up to 2.9 times), see
  [the benchmark report](docs/benchmarks/2026-12-09-initial.md).
  Aalto and CelerXML are 10 to 20 % faster on data
  oriented documents, but accept hundreds of malformed documents of the W3C suite; among the parsers that implement
  XML 1.0 correctly, ph-xml-parser is the fastest (see [the second report](docs/benchmarks/2026-12-09-large-document-and-tree-models.md)).
* Also on large documents: a deeply nested 50 MB document (1 million elements) and a 20 MB UBL invoice: SAX 2.2 to
  2.3 times the JDK's speed, DOM build in less than half the time of the JDK DOM, Saxon's TinyTree and phoxtrot, see [the second report](docs/benchmarks/2026-12-09-large-document-and-tree-models.md).
* StAX: 1.3 to 3 times as fast as the JDK's StAX parser and faster than Woodstox on all benchmark documents (on
  `attributes` and CJK text only within the noise), the fastest of all on UTF-16; Aalto is 7 to 25 % faster on the
  other large documents, about equal on a 5 KB document and on CJK text.
  See [the StAX report](docs/benchmarks/2026-12-15-stax.md).
* The compact DOM needs 1.7 to 4.4 times less heap than the JDK DOM (13 bytes per node, indentation not stored as
  text) and is the smallest tree model on all benchmark documents as long as it is not fully traversed (on the 20 MB
  invoice 18 MB against 27 MB for Saxon's TinyTree and 69 MB for the JDK DOM).
* Property based tests compare it with the JDK parser on random and damaged documents; the deviations they found are
  JDK deviations from the specifications, listed in [jdk-differences.md](docs/jdk-differences.md).

## Modules

| Module | Content |
|---|---|
| `ph-xml-parser-core` | Encoding detection and decoders, the pull scanner, DTD processing and validation, SAX2 `XMLReader`, JAXP `SAXParserFactory` |
| `ph-xml-parser-dom` | Fast (mutable) and compact (read-only) W3C DOM Level 3 Core, JAXP `DocumentBuilderFactory` |
| `ph-xml-parser-stax` | StAX `XMLStreamReader` and `XMLEventReader`, `XMLInputFactory` (reading only, no writer) |
| `ph-xml-parser-jaxp-services` | Only `META-INF/services` registrations: add it to make ph-xml-parser the JAXP default (`SAXParserFactory.newInstance ()`, `DocumentBuilderFactory.newInstance ()`, `XMLInputFactory.newInstance ()`) |
| `ph-xml-parser-conformance` | W3C XML test suite harness (not deployed) |
| `ph-xml-parser-benchmark` | JMH benchmarks against the JDK parser, Xerces, Woodstox, Aalto, CelerXML, BFO SAX, MXParser, Saxon and phoxtrot, a W3C well-formedness check of all of them, and the command line tool `ph-xml-parser-bench` for your own XML files (standalone, not deployed) |

Requires Java 21.

## Usage

Explicitly:

```java
// SAX
SAXParserFactory aSPF = new PhXmlSAXParserFactory ();            // or new PhXmlCompactSAXParserFactory ()
aSPF.setNamespaceAware (true);
aSPF.newSAXParser ().parse (aInputStream, aHandler);

// DOM
DocumentBuilderFactory aDBF = new PhXmlDocumentBuilderFactory (); // or new PhXmlCompactDocumentBuilderFactory ()
aDBF.setNamespaceAware (true);
Document aDoc = aDBF.newDocumentBuilder ().parse (aInputStream);

// StAX
XMLInputFactory aXIF = new PhXmlXMLInputFactory ();               // or new PhXmlCompactXMLInputFactory ()
XMLStreamReader aReader = aXIF.createXMLStreamReader (aInputStream);
```

By class name: `SAXParserFactory.newInstance ("com.helger.xmlparser.sax.PhXmlFastSAXParserFactory", null)` (also
`PhXmlCompactSAXParserFactory`, `com.helger.xmlparser.dom.PhXmlFastDocumentBuilderFactory`,
`PhXmlCompactDocumentBuilderFactory`, `com.helger.xmlparser.stax.PhXmlFastXMLInputFactory`,
`PhXmlCompactXMLInputFactory`).
As JAXP default: add `ph-xml-parser-jaxp-services`.

```xml
<dependency>
  <groupId>com.helger.xmlparser</groupId>
  <artifactId>ph-xml-parser-dom</artifactId>  <!-- or ph-xml-parser-core for SAX only -->
  <version>0.9.0-SNAPSHOT</version>
</dependency>
```

## The two flavours

| | fast | compact |
|---|---|---|
| Input buffers | 64K characters, 64 KB bytes, reused between parses | 4K characters (grow only for single larger tokens) |
| Symbol table | large, kept between parses | small, dropped between parses when it grew |
| DOM | complete mutable DOM Level 3 Core, one object per node with three links and a shared name object | read-only: parallel arrays in document order (like Saxon's TinyTree, 13 bytes per node, indentation white space stored as a code instead of text), all text in one Latin-1 or UTF-16 store, node objects created on demand and cached so `==` works; modifications throw `NO_MODIFICATION_ALLOWED_ERR`, `newDocument ()` gives a mutable fast document, nodes can be imported into it |

Both read exactly the same language and report the same events.

## Features

* XML 1.0 (Fifth Edition), XML 1.1 (Second Edition), Namespaces in XML 1.0 (Third Edition) and Namespaces in XML 1.1
  (Second Edition).
  A document labelled 1.1 is parsed by the rules of XML 1.1; any other 1.x is processed as 1.0, as XML 1.0 section 2.8
  requires.
  The differences are decided once per document, so that XML 1.0 documents pay nearly nothing for the XML 1.1
  support.
  Unicode normalisation is not checked (optional in XML 1.1).
  Opt out of XML 1.1 (documents labelled 1.1 are then parsed as 1.0): the SAX feature `http://xml.org/sax/features/xml-1.1`
  (`PhXmlXMLReader.FEATURE_XML11`) set to `false` (SAX parser, DOM factory feature, StAX factory property),
  `XmlParserSettings.setXml11Enabled (false)`.
  Opt in: the name rules of the fourth edition (Appendix B), as the JDK parser applies them, with the property
  `PhXmlXMLReader.PROPERTY_NAME_RULES` set to `EXmlNameRules.FOURTH_EDITION` (SAX parser, DOM factory attribute,
  StAX factory property).
* Every encoding the JDK supports.
  UTF-8 (strict: overlong forms, encoded surrogates, values above U+10FFFF are
  errors), UTF-16, ISO-8859-1 and US-ASCII have hand written decoders (SWAR ASCII detection, no copying of the
  detection buffer); detection per XML 1.0 Appendix F (byte order marks, UTF-16/UTF-32 without BOM, EBCDIC).
* Full DTD processing: internal and external subset, parameter entities, conditional sections, attribute defaults and
  normalisation, entities (internal, external, unparsed), notations.
  Validating mode checks all validity constraints.
* SAX2: all standard features, `Attributes2`, `Locator2`, `EntityResolver2`, `LexicalHandler`, `DeclHandler`.
* StAX: `XMLStreamReader` (zero copy text), `XMLEventReader`, filtered readers, all standard properties including
  `IS_VALIDATING` (DTD validation, validity errors go to the `XMLReporter`), `XMLResolver`, `XMLEventAllocator`.
* JAXP: `FEATURE_SECURE_PROCESSING`, `ACCESS_EXTERNAL_DTD`, the JDK entity limits (`jdk.xml.*` and the Oracle
  property names), the Apache features `disallow-doctype-decl` and `nonvalidating/load-external-dtd`, `setSchema`
  (SAX: validation while parsing through the schema's `ValidatorHandler`; DOM: the built tree is validated, without
  schema default values) and the JAXP 1.2 `schemaLanguage`/`schemaSource` properties.
* Security: limits on entity expansions (billion laughs), entity sizes, attributes per element, element depth and
  name length, all with the JDK defaults.
* XInclude 1.0 (Second Edition) for SAX and both DOMs (`setXIncludeAware (true)`, needs namespace processing):
  XML and text includes, fallbacks, `xml:base` and `xml:lang` fix-ups (the Apache features
  `xinclude/fixup-base-uris` and `xinclude/fixup-language`), XPointer shorthand pointers (DTD IDs and `xml:id`) and
  the `element()` scheme.
  The `xpointer()` scheme is not supported (an include using it falls back as for a missing
  resource), nor is XInclude through StAX.

## Design

The design decisions (one pull scanner for SAX and DOM, zero copy character data, symbol table, own decoders, the two
flavours and their DOMs, security defaults, testing strategy) and their trade-offs are described in
[docs/design.md](docs/design.md).
Deviations of the JDK parser from the specifications found by the tests are listed
in [docs/jdk-differences.md](docs/jdk-differences.md); benchmark reports are in [docs/benchmarks](docs/benchmarks).

## Building

```bash
mvn install                       # build with unit and property tests
mvn verify -Pconformance          # plus the W3C XML test suite
mvn install -Pcoverage            # with the coverage gate: at least 90 % instruction coverage per module
```

The conformance tests expect the unpacked W3C suite (https://www.w3.org/XML/Test/xmlts20130923.tar.gz) in
`../../git-thirdparty/xmlconf`, or set `-Dxmlparser.xmlconf.dir=...`.
Reports go to `ph-xml-parser-conformance/target/`.
[docs/conformance.md](docs/conformance.md) describes how to get the suite, run it and read the results.

Property tests: `-Dph.property.tries.factor=50` for a longer run, `-Dph.property.seed=<n>` to replay a failure.

## Benchmark your own XML

`ph-xml-parser-bench` parses your XML files with every supported parser and API and measures them with JMH: SAX
(JDK, Xerces, Woodstox, Aalto, CelerXML, BFO SAX, MXParser, ph-xml-parser fast and compact), StAX (JDK, Woodstox,
Aalto, ph-xml-parser fast and compact) and DOM / tree build plus traversal (JDK, Xerces, Saxon TinyTree, phoxtrot XDM,
ph-xml-parser fast and compact).

```bash
mvn install -DskipTests                                    # the parser modules
cd ph-xml-parser-benchmark && mvn package -DskipTests      # builds target/ph-xml-parser-bench.jar
java -jar target/ph-xml-parser-bench.jar my-invoice.xml my-documents/
java -jar target/ph-xml-parser-bench.jar --api sax,stax --impl jdk,woodstox,ph-xml-parser-fast --format md,json -o report big.xml
java -jar target/ph-xml-parser-bench.jar --help            # all options; --list shows all parsers and versions
```

Or in one step: `ph-xml-parser-benchmark/bench.sh my-invoice.xml [options]` builds the jar if it is missing and runs
the tool with the given file.

* Each file is first parsed once by every parser: a parser that fails is reported with its error message and not
  measured, and a parser that sees a different document than the majority of its API (number of elements,
  attributes, text characters) is marked `MISMATCH`.
* Then one JMH run per parser, each in its own JVM.
  Presets: `quick` (default: 1 fork, 2 warm-up and 5 measurement
  iterations of 1 s, about 9 s per parser and file), `default` (the settings of the reports in `docs/benchmarks`) and
  `thorough` (2 forks); `--alloc` adds the bytes allocated per parse, `--memory` the retained heap of the trees.
* External DTDs and entities are resolved to empty content by default, the same for all parsers and without network
  access; `--external on` lets each parser load them with its default behaviour.
* Output: console tables (default), Markdown, JSON or XML (schema `ph-xml-parser-bench-report.xsd` in the jar), to
  stdout or with `-o` to files.
  Progress goes to stderr.
* BFO SAX is not on Maven Central: build with `-Pbfo` after installing it (see `CLAUDE.md`), otherwise it is listed as
  not available.

# News and noteworthy

v0.9.0 - work in progress
* Initial version: pull scanner, SAX and DOM in a fast and a compact flavour, DTD validation, JAXP factories, W3C XML
  test suite at 100 % of the applicable tests
* Benchmarks with a 50 MB nested document and a 20 MB UBL invoice; Aalto, CelerXML, BFO SAX and MXParser added to the SAX comparison, Saxon
  TinyTree and phoxtrot XDM to the tree and memory comparisons; W3C well-formedness check of all compared parsers
* Design decisions documented in `docs/design.md`
* Compact DOM: smaller array layout, 13 instead of 21 bytes per node (no parent array, no attribute count),
  indentation white space stored as a code instead of text: 35 to 45 % less memory
* Unit tests for all packages of `ph-xml-parser-core` (about 350 tests); fixes for the bugs they found:
  supplementary characters with surrogate-like low bits rejected in names, a possible endless loop with tiny buffers
  in non-UTF encodings, `EntityResolver2.getExternalSubset` not called, SAX features changing each other,
  `Attributes.getIndex (uri, localName)` without namespace processing, DTD validation not restored after resetting
  the JAXP 1.2 schema language
* Property based tests against reference models written from the specifications (encoding detection, entity
  expansion and limits, structural limits, tokenized attribute normalisation, URI resolution, namespace scoping, the
  `Attributes2` view, ID/IDREF validation, declaration events, attribute defaults) and robustness against damaged
  input; fixes: system identifiers are resolved by RFC 3986 (was RFC 2396 via `java.net.URI`), no prefix mapping
  events for a declaration of the predeclared `xml` prefix
* Inline comments in all packages; fixes for the bugs found while writing them: `CharsetDecodingReader.read` could
  return 0 when the decoder's flush needed room for a surrogate pair, a malformed reference in the replacement text
  of an entity used in an attribute value was only a validity error in a DTD with parameter entity references,
  schema location hints are now resolved through the reader's `EntityResolver`, `xml:base` in the fast DOM is
  resolved by RFC 3986, `compareDocumentPosition` is consistent for disconnected roots with the same identity hash
  code, an empty attribute of the compact DOM has no child in `getChildNodes`, user data handlers of compact nodes
  are called on import
* Tests with entity resolvers that throw or return unusable input sources (SAX, DOM, schema location hints); fixes:
  an input source without stream and system ID from the entity resolver is an `IOException` (for schema location
  hints: nothing is loaded) as with the JDK, instead of opening the declared system ID without the
  `accessExternalDTD` check; a stream that fails during the encoding detection is closed; an `IOException` or
  `SAXException` of the entity resolver for a schema location hint reaches the caller unchanged
* StAX support (issue #1): new module `ph-xml-parser-stax` with `XMLStreamReader`, `XMLEventReader` and
  `XMLInputFactory` in both flavours, registered in `ph-xml-parser-jaxp-services`; behaviour that the StAX
  specification leaves open follows the JDK.
  New scanner settings `keepDoctypeText` (the document type declaration
  as written) and `processDtd` (read the internal subset for well-formedness only).
  The W3C suite runs through StAX
  too (eight modes); `StaxPropertyTest` compares with the JDK's StAX reader; StAX benchmark against the JDK, Woodstox
  and Aalto; `docs/conformance.md` explains how to get and run the W3C suite.
  A StAX reader that reaches
  END_DOCUMENT leaves its scanner (buffers, symbol tables) to the next reader of the same factory and thread: a
  5 KB document now takes 8 instead of 18 µs
* UTF-8 decoding of 3 byte sequences (most non-Latin scripts) about 27 % faster: the overlong and surrogate check
  tests the lead byte first instead of the unpredictable second byte
* Hotspot profile of SAX, StAX and DOM on small and large documents (`docs/benchmarks/2026-12-23-hotspots.md`).
  UTF-8 decoding copies long ASCII runs with the JDK's US-ASCII decoder (vectorised intrinsics): SAX 12 to 16 % faster on invoices of 5 KB to 20 MB, 29 % on prose.
  The DOM document builder of the fast flavour reuses its tree builder (and its white space cache) for all documents.
  `ProfileMain` profiles StAX and DOM too.
* XInclude support (issue #2) for SAX and both DOMs: XInclude 1.0 Second Edition with XPointer shorthand pointers and
  the `element()` scheme, both fix-ups, the Apache features `xinclude`, `xinclude/fixup-base-uris` and
  `xinclude/fixup-language`; `setXIncludeAware (true)` no longer fails.
  A subclass of the scanner, loaded only when
  XInclude is switched on; `XmlScanner` is no longer `final`
* XInclude passes the W3C XInclude test suite (151 of 151 applicable tests, SAX and DOM, both flavours); new
  `XIncludeConformanceIT` in the conformance profile, `XIncludePropertyTest` compares with the JDK's XInclude
* New command line tool `ph-xml-parser-bench` (module `ph-xml-parser-benchmark`, standalone jar): benchmarks your own
  XML files with all supported SAX, StAX and DOM parsers via JMH, checks that all parsers see the same document, and
  writes the report as console tables, Markdown, JSON or XML.
  The parser list and the per-parse work are now shared
  by the JMH benchmarks and the tool (`ParseTargets`, `Workloads`); BFO SAX moved to the Maven profile `bfo`
* New class `CXmlParserVersion` with the constants `BUILD_VERSION` and `BUILD_TIMESTAMP` (the runtime version of
  ph-xml-parser)
* XInclude: `xpointer`s are evaluated on the acquired infoset (the included document with its own inclusions done),
  intra-document references on the source infoset, as XInclude 4.2 requires; `ACCESS_EXTERNAL_DTD` also restricts
  included resources the parser opens itself (unlike the JDK), a denied access is a resource error so `xi:fallback`
  applies; `xml:lang=""` means no language in the fix-up; U+FEFF is kept in UTF-16LE/BE and UTF-32LE/BE text
  includes; an `href` with an invalid percent encoding is a fatal error
* Fixed: `UriHelper.relativize` with dot segments in the base URI
* Compact DOM: `getBaseURI` applies `xml:base` on elements and gives the parent's base URI for processing
  instructions and entity references, as the fast DOM (DOM Level 3 Core); it was the document URI for every node
* The build checks main and test code with forbidden-apis (signatures of `ph-forbidden-apis`).
  The core splits strings with the new `StringSplitHelper` instead of `String.split`.
* Renamed the abstract classes of the fast DOM to `AbstractFastNode`, `AbstractFastParentNode` and
  `AbstractFastCharacterData`
* Annotations for returned collections (`@ReturnsMutableObject`, `@ReturnsMutableCopy`), stream ownership
  (`@WillCloseWhenClosed`, `@WillNotClose`), the JAXP factories (`@IsSPIImplementation`) and
  `PhXmlXMLEventReader.remove` (`@UnsupportedOperation`).
  `DomAlgorithms` is `@ThreadSafe` instead of `@Immutable`; the StAX DTD event copies its entity and notation lists.
* GitHub Actions build on Java 21 and 25 with a snapshot deployment from the Java 21 job
* New property `PhXmlXMLReader.PROPERTY_NAME_RULES` (`http://helger.com/ph-xml-parser/properties/name-rules`, also
  for the DOM factories as attribute and for the StAX factory, `XmlParserSettings.setNameRules`): opt in to the name
  rules of XML 1.0 (Fourth Edition), Appendix B, with `EXmlNameRules.FOURTH_EDITION`.
  The JDK parser applies these rules, so the parser then accepts and rejects exactly the names the JDK parser does
* XML 1.1 and Namespaces in XML 1.1 (on by default, the SAX feature `xml-1.1` is now `true` and writable): the line
  ends NEL, LSEP and CR NEL, the restricted characters #x7F-#x9F only as character references, character references
  to the control characters #x1-#x1F, the name rules of XML 1.1 (also with `EXmlNameRules.FOURTH_EDITION` set) and
  the undeclaration of prefixes (`xmlns:p=""`).
  Documents labelled 1.1 were parsed as XML 1.0 before; `XmlParserSettings.setXml11Enabled (false)` or the feature
  set to `false` keeps that.
  The differences are decided once per document (other stop tables, line end normalisation in `fill ()`), so that XML
  1.0 documents pay nearly nothing for them.
  The W3C suite runs its XML 1.1 and Namespaces 1.1 tests too (2,272 applicable tests, 100 %); `SaxPropertyTest` and
  `StaxPropertyTest` compare random XML 1.1 documents with the JDK (its XML 1.1 bugs are listed in
  `docs/jdk-differences.md`)
  (checked for every character of the Basic Multilingual Plane).
  The default stays the fifth edition.
* Coverage gate: `mvn install -Pcoverage` fails a module below 90 % instruction coverage of its unit tests; unit tests
  added for the DOM and StAX modules to reach it

