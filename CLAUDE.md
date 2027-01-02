# ph-xml-parser - notes for Claude

A JAXP compliant XML 1.0 (Fifth Edition) and XML 1.1 (Second Edition) parser in pure Java 21 with SAX, DOM and StAX,
in two flavours: FAST (throughput) and COMPACT (memory). Documents labelled 1.1 are parsed by the rules of XML 1.1 and
Namespaces in XML 1.1 (opt-out `XmlParserSettings.setXml11Enabled`, SAX feature `xml-1.1`); any other 1.x is parsed
as 1.0 (XML 1.0 5th edition section 2.8). Zero runtime dependencies: jspecify and ph-annotations are `optional` (annotations
only), ph-commons is used in tests only.

## Build

- `mvn install` (JDK 21; switch with `j21`). Parent POM `com.helger:parent-pom`, ph-commons BOM for test libraries.
- Coverage gate: `mvn install -Pcoverage` (JaCoCo, the `coverage` profile of the parent POM plus a `check` in the root
  POM, as in ph-commons and phoxtrot) fails a module below `jacoco.check.minimum` (0.90) instruction coverage of its unit
  tests; the conformance module sets `jacoco.skip`. New code comes with tests that keep every module above the limit.
- W3C conformance: `mvn verify -Pconformance` (module `ph-xml-parser-conformance`, `XmlConformanceIT`, failsafe). The suite
  (xmlts20130923) lives outside the repo in `../../git-thirdparty/xmlconf` (system property `xmlparser.xmlconf.dir`); never
  copy it in. It runs all 2272 applicable tests (XML 1.1 and Namespaces 1.1 included) in eight modes (SAX/StAX x fast/compact x
  non-validating/validating); tests only for editions 1-4 (313) are not applicable. Reports: `ph-xml-parser-conformance/target/conformance-*.txt`.
  The gate is 100 %: there is no accepted-failure list in use (`src/test/resources/accepted-failures-*.txt` would be
  read if it existed - do not add one without the user's consent).
- XInclude conformance: the same profile runs `XIncludeConformanceIT` against the W3C XInclude suite (XIncl20060927) in
  `../../git-thirdparty/XIncl20060927` (system property `xmlparser.xinclude.dir`; never copy it in either): SAX and DOM x
  fast/compact, 151 applicable of 174 tests, gate 100 %. Not applicable: `xpointer()` scheme, unexpanded and unparsed
  entities; the four network tests only with `-Dxmlparser.xinclude.network=true`. Reports:
  `target/xinclude-conformance-*.txt`. `XIncludePropertyTest` (core) compares with the JDK's XInclude; its filtered
  deviations are the XInclude rows of `docs/jdk-differences.md` - keep both in sync.
- Benchmarks: `ph-xml-parser-benchmark` (JMH, standalone POM, not in the reactor, never installed); it also builds the
  command line tool `target/ph-xml-parser-bench.jar` (shaded) for benchmarking user files; `bench.sh <file> [options]`
  builds it if missing and runs it.
- Fuzzing: `ph-xml-parser-fuzz` (Jazzer 0.30.0 with JUnit 5, standalone POM like the benchmark, needs the reactor
  installed first). One target, `ParserFuzzTest.fuzzParsers`: SAX, StAX and DOM, secure presets (resolver must never be
  called) and permissive settings (resolver gives empty content, nothing is read from anywhere), fast against compact
  flavour. Without `-Pfuzz` (sets `JAZZER_FUZZ` and switches off JUnit's timeout, which would apply to the whole
  run; Jazzer hands `@Timeout` to libFuzzer per input) it only replays `ParserFuzzTestInputs/fuzzParsers`; a finding goes in there as a
  regression input with the fix. `jazzer.instrument` in its POM makes Jazzer instrument the parser jars. From the IDE: run the test class
  `ParserFuzzMain` as a Java application (sets `JAZZER_FUZZ` as system property, which Jazzer also reads, plus
  `jazzer.instrument`, and launches `ParserFuzzTest` with JUnit's timeout off); stopping it mid-run makes libFuzzer
  write a bogus `crash-*` ("fuzz target exited") into the inputs folder - delete it. Nightly:
  `.github/workflows/fuzz.yml`.
- forbidden-apis runs on main and test code (root POM, signatures of `ph-forbidden-apis`). Main code cannot use the
  ph-commons replacements: split strings with `StringSplitHelper` (core, `parser`); `CXmlParserVersion`
  (`java.util.Properties`) and `PhXmlSAXParser` (JAXP's deprecated `org.xml.sax.Parser`) are excluded in the root
  POM. Test code uses the ph-commons replacements (`ph-base` is a test dependency of every module).
- Runtime version: `com.helger.xmlparser.CXmlParserVersion` (`BUILD_VERSION`, `BUILD_TIMESTAMP`) in the core, read from
  the filtered `ph-xml-parser-version.properties` with plain JDK means (the core has no runtime dependencies).
- Names: project `ph-xml-parser` (formerly "phexp"), groupId and base package `com.helger.xmlparser`, modules
  `ph-xml-parser-*` (directory = artifactId), public classes prefixed `PhXml`. Upstream:
  https://github.com/phax/ph-xml-parser

## Modules and packages

| Module | Packages | Content |
|---|---|---|
| `ph-xml-parser-core` | `com.helger.xmlparser.io` | encoding detection (XML 1.0 Appendix F), hand written UTF-8/UTF-16/Latin-1/ASCII readers, `CharsetDecodingReader` for every other JDK charset |
| | `com.helger.xmlparser.parser` | `XmlScanner` (pull scanner, the core), `AbstractDtdScanner`, `AbstractScannerBase`, `SymbolTable`/`XmlName`, `XmlChars`, `XmlParserSettings`, `EParserFlavour` |
| | `com.helger.xmlparser.dtd` | DTD model, content model automaton (Glushkov, lazily determinised) |
| | `com.helger.xmlparser.sax` | `PhXmlXMLReader` (SAX2), JAXP `PhXmlSAXParserFactory` (+ `PhXmlFastSAXParserFactory`, `PhXmlCompactSAXParserFactory`), schema validation via `ValidatorHandler` |
| | `com.helger.xmlparser.xinclude` | `XIncludeScanner` (subclass of `XmlScanner`, XInclude 1.0 for SAX and both DOMs), `XPointer` (shorthand and `element()`) |
| `ph-xml-parser-dom` | `com.helger.xmlparser.dom` | JAXP `DocumentBuilderFactory`, shared DOM algorithms |
| | `com.helger.xmlparser.dom.fast` | fast flavour: complete, mutable W3C DOM Level 3 Core |
| | `com.helger.xmlparser.dom.compact` | compact flavour: read-only DOM over parallel arrays (TinyTree-like), node objects created on demand and cached for identity |
| `ph-xml-parser-stax` | `com.helger.xmlparser.stax` | StAX: `PhXmlXMLStreamReader` (loop over `XmlScanner`), `PhXmlXMLEventReader`, `PhXmlXMLEventAllocator`, `PhXmlXMLInputFactory` (+ Fast/Compact) |
| `ph-xml-parser-jaxp-services` | - | only `META-INF/services` registrations: opt-in replacement of the JDK default parsers |
| `ph-xml-parser-conformance` | `com.helger.xmlparser.conformance` | W3C XML test suite harness (not deployed) |

## Architecture rules

- The scanner is a pull scanner: `XmlScanner.next ()` returns int tokens; SAX (`PhXmlXMLReader`) and the DOM builders
  are loops over it. Character data is handed out as a range of the input buffer (zero copy), valid until the next
  `next ()`. Attribute values live in one `TextBuffer`; strings are created on request only.
- Names come from the `SymbolTable` (one interned `XmlName` per distinct name, prefix and local part precomputed);
  compare names by identity. Namespace URIs are canonicalised in a second symbol table.
- Nothing a document controls may cost quadratic time (#12): the `SymbolTable` switches to a seeded hash once a
  lookup walks more than `MAX_CHAIN_LENGTH` entries; a new lookup structure keyed by names uses identity maps over the
  interned names or `String` keys in a `HashMap` (colliding comparable keys are kept in a tree), never a list walked
  per name or a set of records (their `hashCode` is chosen by the document).
  `XmlScanner` indexes the namespace bindings from `NS_INDEX_MIN_BINDINGS` on and checks more than
  `MAX_ATTRS_COMPARED` attributes with a set.
- Buffer invariant: `fill ()` keeps characters from `m_nMark` (or `m_nPos`); any index kept across a fill must be the
  mark. Text chunks end at buffer ends (SAX may get several `characters` calls for one text node).
- Internal entity replacement text is scanned in place from its `char []` (frame without reader): never modify an
  entity's array (line end normalisation in place happens only in frames with a reader).
- The DTD is a cold path (correctness first, plain collections); real world validation is XSD via JAXP `setSchema`.
- Name rules (`EXmlNameRules`, `XmlParserSettings.setNameRules`, property `PhXmlXMLReader.PROPERTY_NAME_RULES`): the
  5th edition by default, the 4th edition (Appendix B, the JDK's rules) as opt-in. Every name check of the parser
  (scanner, DTD, validity of tokenized values, `XmlName.isValidQName (EXmlNameRules)`) takes the rules of its
  document (`AbstractScannerBase.m_eNameRules`: those of the settings, in an XML 1.1 document always the 5th edition);
  a new one must too. The DOM API checks (`createElement` and co.) and
  XPointer stay on the 5th edition. `NameRulesTest` compares the 4th edition with the JDK for every BMP character.
- XML 1.1 must cost XML 1.0 documents nearly nothing (`docs/design.md`, section XML 1.1): one flag per document
  (`AbstractScannerBase.m_bXml11`, set after the XML declaration of the document entity, applies to all its entities).
  Line ends NEL, LSEP, CR NEL are normalised to LF in `fill ()` (frame flag `m_bXml11LineEnds`, set after the XML or
  text declaration), so the scanner only ever sees LF. The restricted characters #x7F-#x9F are only an error in text
  read from a reader, not in the replacement text of internal entities (which may also contain #x1-#x1F); the hot
  loops take their stop table once per call (`Xml11Chars` only for XML 1.1 documents, never loaded otherwise), the
  fast runs of comments, PIs and CDATA stop from #x7F on in XML 1.1. A new loop over literal text must do the same.
  Character references are checked with `isCharRefValue`; `xmlns:p=""` binds p to "", which the lookup treats as
  unbound.
- `XmlScanner` is not `final` only for `XIncludeScanner`: never subclass it otherwise, and create the XInclude scanner
  only through `XIncludeScanner.create` (return type `XmlScanner`) when XInclude is on, so that the class is never
  loaded otherwise and the accessors stay monomorphic. A new public accessor of `XmlScanner` must be overridden in
  `XIncludeScanner` (forward to the child scanner of the current token). Internal callers inside the scanner (e.g.
  `getCurrentBaseURI` for the DTD) must not be overridden.
- Errors: fatal errors go through `AbstractScannerBase.fatal` (reported to the ErrorHandler, then thrown); validity
  errors through `vc`/`error` (only when validating).
- Security defaults follow the JDK (entity expansion and size limits on, external access "all"); the name length
  limit is 100,000 (the JDK's 1,000 rejects valid W3C tests).
- `DomAlgorithms` (textContent, namespace lookups, isEqualNode, compareDocumentPosition, wholeText, element base URI) only uses the
  plain `org.w3c.dom` interfaces and is shared by both DOM flavours: keep its signatures stable and its walks iterative.
- Fast DOM (`AbstractFastNode`): three references per node (owner = parent / owner element / document, next, previous; the
  previous of the first child is the last child), one shared immutable `FastName` per name (cache in `FastDocument`),
  attributes as an array in the element, user data in one document-level `IdentityHashMap`. One document-wide
  modification counter invalidates the child index cache, the live `getElementsByTagName` lists and the ID map; every
  mutation must increment it. `internal*` methods are unchecked fast paths for `FastDomBuilder` only.
- Compact DOM (`CompactDocument`): parallel arrays in document order, 13 bytes per node: kind byte (with flags
  has-children and element content whitespace), next (next sibling, or `-1 - parent` for the last child: there is no
  parent array), alpha (element: first attribute or -1; character data and PI: start in the character store;
  indentation white space - newlines then only spaces or only tabs - is a negative code instead of stored text) and
  beta (element, entity reference, PI: name code; character data: length). First child = index + 1 if the
  has-children flag is set; the last attribute of an element has `ATTR_LAST`; PI data lengths are in a side table.
  Attributes in their own arrays, all text and attribute values in one character store that is Latin-1 bytes until the
  first other character. Read character data only through `getCharacterData`/`appendCharacterData` (inline white
  space). The builder must end the pending text node (`_endPendingText`) before appending anything else to the store.
  Node objects are created on demand and cached per index (identity); tree nodes (`AbstractCompactTreeNode`) cache
  their parent index (known when reached from the parent or a sibling, otherwise found by following the next links);
  element objects have no attribute map field (a new view per `getAttributes ()`), so every node object stays at 24
  bytes; everything modifying throws NO_MODIFICATION_ALLOWED_ERR,
  creating nodes NOT_SUPPORTED_ERR. `newDocument ()` and `getImplementation ()` give the mutable fast DOM.
- StAX (`PhXmlXMLStreamReader`): a loop over `XmlScanner` like SAX; the factory turns the StAX properties into
  `XmlParserSettings` (limits, flavour and `accessExternalDTD` go through an internal `PhXmlXMLReader` so that the
  property names are mapped exactly as for SAX) and each reader gets a copy. Non-replacing mode uses entity
  boundaries: an internal entity becomes one ENTITY_REFERENCE and its tokens are skipped up to the matching
  END_ENTITY; external entities are still expanded (JDK). The DTD event text is `Dtd.getDoctypeText ()`
  (`keepDoctypeText`); `SUPPORT_DTD=false` is `processDtd=false`. Text is zero copy except when coalescing (own
  buffer, the token after the text is kept as pending). Caller streams are wrapped so that `close`/`reset` never
  closes them. The factory caches its `StaxReaderConfig` (dropped on every property change); the config keeps one
  idle `XmlScanner` per thread (soft reference), which a reader takes on creation and gives back only at
  END_DOCUMENT - after that the reader must not touch the scanner (getters check the event type or `m_bReleased`). The
  event allocator creates own classes (`AbstractStaxEvent` subclasses) for every event whose JDK form lacks
  information or does not write XML (start document and element, attribute, namespace, character data, DTD, entity
  and notation declarations); their getters answer as the JDK's (`StaxOwnEventsTest`), their `writeTo` writes XML
  that reads back to the same events (`StaxPropertyTest.testWriteAsEncodedUnicodeRoundTrip`). Where StAX leaves behaviour open, match the JDK (probe it) and list deviations in
  `docs/jdk-differences.md`.
- Tests: unit tests per package of `ph-xml-parser-core` (`io`, `parser`, `dtd`, `sax`); a test that shows an open bug
  stays as its own method with `@Ignore ("<bug>")` until the fix. Reference model property tests (`*PropertyTest`
  in `io`, `parser`, `sax`, `dtd` other than `SaxPropertyTest`) compare with a model computed by the test from the
  specifications, never with the code under test. `SaxPropertyTest` compares with the JDK parser; its documented JDK deviations (leniencies, 4th edition name
  rules, version 1.x, DTD PIs, entity end events, XML 1.1 bugs of the JDK) are listed in `docs/jdk-differences.md` -
  keep both in sync. `RandomXmlGenerator.setXml11 (true)` generates XML 1.1 documents; it leaves out what the JDK's
  XML 1.1 support gets wrong (entity references in attribute values, a trailing PI without data, literal TABs in
  attribute values without namespaces).
  `StaxPropertyTest` (module `ph-xml-parser-stax`) does the same against the JDK's StAX reader (stream and event
  reader, both flavours, namespaces, coalescing and replacing on and off); the StAX deviations it filters (attribute
  names without namespaces, DTD default attributes, XML 1.1: xmlns attributes, encoding/standalone, namespace
  processing when off) are in the StAX table of `docs/jdk-differences.md`.
  Further property tests: `FastDomMutationPropertyTest` (random DOM changes on the JDK DOM and the fast DOM; where the
  JDK deviates from DOM Level 3 Core the test emulates the specification on the JDK side (`_getJdkOp`), what the
  specification leaves open is skipped (`_isImplementationDependent`); the deviations are in the DOM table of
  `docs/jdk-differences.md`), `DomConfigurationPropertyTest` (model of DOMConfiguration), the JAXP getter tests
  (`SAXParserFactoryGettersPropertyTest`, `DocumentBuilderFactoryGettersPropertyTest`, against the JDK),
  `SAXParserResetPropertyTest`, `StaxEntityDeclarationPropertyTest` and `UriHelperPropertyTest`.
  `PhXmlSecureSax`/`PhXmlSecureDom`/`PhXmlSecureStax` are the presets for untrusted documents; a new security
  setting of the parser belongs in them too (tests `PhXmlSecure*Test` run the usual attacks).
  Shared test helpers (`RandomXmlGenerator`, `SaxEventRecorder`) are in the parser's test-jar.
- Benchmarks: `cd ph-xml-parser-benchmark && mvn clean package`, then `java -cp "target/classes:$(cat target/classpath.txt)"
  org.openjdk.jmh.Main SaxParseBenchmark|StaxParseBenchmark|DomParseBenchmark`; `DomMemoryMain [traverse] [document...]` prints retained
  heap. Tree models (`TreeModels`): JDK, Xerces, ph-xml-parser DOMs, Saxon-HE TinyTree and phoxtrot XDM (both fed by the JDK
  SAX parser). Documents (`BenchData`, fixed seeds): 5 KB invoice, `invoice-10kb`/`-20kb`/`-50kb` (small
  UBL invoices, only used by `ProfileMain`), five 2 MB documents, `invoice-20mb` (UBL invoice
  with ~10,000 lines) and `nested-50mb` (deeply nested catalogue, ~1M elements, depth 15); the memory tool needs
  `-Xmx8g` for the large ones;
  `ProfileMain <doc> <parser> <seconds> [sax|stax|dom]` is a loop for JFR (dom: tree build only). Reports in `docs/benchmarks/`. SAX parsers compared: JDK,
  Xerces, Woodstox, Aalto, CelerXML, BFO SAX (threaded and single), MXParser (XmlPull loop) and both flavours;
  StAX parsers compared (`StaxParseBenchmark`, a cursor loop over `XMLStreamReader` doing the work of the SAX
  handler): JDK, Woodstox, Aalto and both flavours;
  `W3cWellFormednessMain` checks all of them against the W3C suite (accept well-formed, reject malformed). BFO SAX is
  not on Maven Central: build it from https://github.com/faceless2/sax (`javac` of `src/main`, without its
  `META-INF/services`) and `mvn install:install-file` it as `com.bfo:bfo-sax:1.0-main-20250625`; it is only on the
  class path with the Maven profile `-Pbfo` (needed for the bfo rows of `SaxParseBenchmark` and `W3cWellFormednessMain`).
- Benchmark tool for user files (`com.helger.xmlparser.benchmark.cli.BenchMain`, `java -jar target/ph-xml-parser-bench.jar
  [options] <file|dir>...`, `--help`): `ParseTargets` is the one list of all targets (`api:impl`, availability, library
  version); the work per parse is in `Workloads` (SAX handler, pull loop, StAX loop) and `TreeModels` (build plus
  traversal), shared with the JMH benchmarks, and fills `ParseCounts`. A new parser goes into its benchmark factory,
  `ParseTargets` and the `@Param` list. Flow: check parse of every target in the tool's JVM (errors, count
  mismatches against the majority of the same API), then `Runner.runSingle` of `UserFileBenchmark` per target and
  file (forked JVMs), optionally `RetainedHeapMain` per DOM target in its own JVM. External DTDs/entities are
  resolved to empty content unless `--external on`. Writers: text, Markdown, JSON, XML (plain JDK, XSD
  `ph-xml-parser-bench-report.xsd`); golden files in `src/test/resources/report/` (regenerate from
  `target/report-actual.*` after an intended change). Library versions come from the filtered
  `ph-xml-parser-bench-libraries.properties`: keep the dependency versions as POM properties.

## Documentation

- `docs/design.md`: design decisions and their reasons - update it when a decision changes or a new one is made.
- `docs/jdk-differences.md`: JDK deviations found by the tests; `docs/benchmarks/`: dated benchmark reports.
- `docs/conformance.md`: how to get and run the W3C suite - keep it in sync with `XmlConformanceIT`.

## Conventions

Follow the global rules (Hungarian notation, `final` parameters, Allman braces, 2 spaces, space before parentheses,
no `@Override` on pure interface implementations, British English). Copyright header "Philip Helger" only.
