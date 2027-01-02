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
| `ph-xml-parser-fuzz` | [Jazzer](https://github.com/CodeIntelligenceTesting/jazzer) fuzz test of SAX, StAX and both DOM flavours on arbitrary bytes (standalone, not deployed) |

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
  <version>0.9.0</version>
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
  Preconfigured parsers for untrusted documents as the OWASP XXE prevention cheat sheet recommends:
  `PhXmlSecureSax` (`SAXParserFactory`, `SAXParser`, `XMLReader`), `PhXmlSecureDom` (`DocumentBuilderFactory`,
  `DocumentBuilder`) and `PhXmlSecureStax` (`XMLInputFactory`).
  They reject any DOCTYPE (StAX: no DTD support), or with `bAllowDoctype` process only the internal subset, and never
  read anything external.
  Unlike [Apache Commons Secure XML](https://commons.apache.org/proper/commons-secure-xml/), which accepts a DOCTYPE
  by default, they reject it unless `bAllowDoctype` is set.
  With it, they behave alike: the external DTD subset and external parameter entities are not read, a reference to an
  external general entity is skipped (SAX `skippedEntity`), and the parse goes on.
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

Fuzzing (after `mvn install` in the root):

```bash
cd ph-xml-parser-fuzz
mvn test                          # regression: only the stored inputs in src/test/resources/.../ParserFuzzTestInputs
mvn test -Pfuzz                   # fuzzing for 10 minutes
```

The fuzz test parses every input with SAX, StAX and both DOM flavours, with the secure presets and with permissive
settings.
It reports any exception other than the one for malformed input, a parse over 10 seconds, a secure preset that asks
its entity resolver for anything, and any difference between the fast and the compact flavour.
A nightly GitHub workflow (`fuzz.yml`) runs it and keeps the corpus between runs.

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

v0.9.1 - 2027-01-02
* Security: parse time stays linear in the document size on crafted names (#12): the symbol table switches to a hash
  with a random seed once a bucket gets longer than 32 entries (names with the same `String` hash), duplicate
  expanded names of more than 16 prefixed attributes are found with a set, and the namespace prefixes are looked
  up in an index once 64 bindings are in scope
* New `SECURITY.md` with the supported versions and how to report a vulnerability
* New module `ph-xml-parser-fuzz`: a Jazzer fuzz test of all APIs and both flavours, run nightly
* `StaxFilteredEventReader.hasNext` keeps the parse error it runs into for the following `nextEvent` (#6, #9)
* `CompactDOMConfiguration.setParameter` throws `NOT_FOUND_ERR` for an unknown parameter name (#4)
* StAX `EntityDeclaration.writeAsEncodedUnicode` writes the entity value with character references, so that the
  written declaration has the same replacement text (#5)
* `DocumentBuilder.isValidating` returns the factory's flag also with the XSD schema language attribute (#7)
* System IDs of entity and notation declarations are reported absolute with the characters as written, no longer
  percent-escaped (#10); new `UriHelper.resolveAsWritten`
* StAX `EntityDeclaration.writeAsEncodedUnicode` also writes carriage returns and supplementary characters as
  character references, which the JDK's StAX reader otherwise changes or drops (#5)
* New StAX factory properties `PhXmlXMLInputFactory.PROPERTY_IGNORE_EXTERNAL_DTD` (the JDK's `ignore-external-dtd`)
  and `PROPERTY_EXTERNAL_PARAMETER_ENTITIES` (#8)
* `SAXParser.reset` restores the parser to the state the factory created it in (#11)
* StAX events: start elements, namespace declarations and character data are own classes whose
  `writeAsEncodedUnicode` writes XML (the JDK's events used before do not); attribute values escape tab, line feed
  and carriage return, and attributes defaulted from the DTD are not written
* StAX `NotationDeclaration`/`EntityDeclaration.writeAsEncodedUnicode` quote a system ID with a double quote in
  single quotes
* DOM: `lookupNamespaceURI ("")` returns `null` (DOM Level 3 appendix B.4); `setPrefix` refuses the prefix `xmlns`
  on an element and any other prefix on an attribute in the `xmlns` namespace (`NAMESPACE_ERR`)
* SAX: `getFeature` of `namespace-prefixes` returns the value set, also without namespace processing (as the JDK)
* A `null` name no longer gives a `NullPointerException`, except in `setFeature` of the JAXP factories, whose
  contract requires it: `DocumentBuilderFactory.setAttribute`/`getAttribute` throw `IllegalArgumentException` (as JAXP
  specifies), `DocumentBuilderFactory.getFeature` throws `ParserConfigurationException`, and `SAXParserFactory.getFeature`
  and the `XMLReader` feature and property methods throw `SAXNotRecognizedException`
* New `PhXmlSecureSax`, `PhXmlSecureDom` and `PhXmlSecureStax`: preconfigured parsers for untrusted documents (no
  DOCTYPE, or with `bAllowDoctype` no external access at all; secure processing and its limits; no XInclude), as the
  OWASP XXE prevention cheat sheet recommends
* New property tests: DOM changes against the JDK DOM and DOM Level 3 Core (`FastDomMutationPropertyTest`),
  `DOMConfiguration` against a model of the specification, the JAXP factory getters against the JDK, StAX
  `writeAsEncodedUnicode` round trips, entity declarations written and read back by the JDK, `SAXParser.reset`
  against a new parser, and `UriHelper` against RFC 3986

v0.9.0 - 2027-01-01
* Initial release
* XML 1.0 (Fifth Edition), XML 1.1 (Second Edition), Namespaces in XML 1.0 and 1.1, with the name rules of the fourth
  edition as opt-in
* A pull scanner with SAX2, DOM Level 3 Core and StAX on top, each in a fast and a compact (memory saving) flavour
* Full DTD processing and validation, JAXP schema validation via `setSchema`, XInclude 1.0 for SAX and DOM
* JAXP factories with the JDK's security properties and limits, opt-in registration as the default parsers
  (`ph-xml-parser-jaxp-services`)
* Passes all applicable tests of the W3C XML Conformance Test Suite and the W3C XInclude test suite
* Property based tests against the JDK parser and against reference models of the specifications; the JDK's
  deviations are listed in `docs/jdk-differences.md`
* JMH benchmarks against the JDK, Xerces, Woodstox, Aalto and others, and the command line tool `ph-xml-parser-bench`
  to benchmark your own XML files
* Runtime version in `CXmlParserVersion`
