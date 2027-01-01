# ph-xml-parser design decisions

This document records how ph-xml-parser is built and why. Each section gives the decision, the reason and, where it applies,
the price paid. Measured figures are from the [benchmark reports](benchmarks/).

## Goals and scope

| Decision | Reason |
|---|---|
| XML 1.0 (Fifth Edition) and XML 1.1 (Second Edition), Namespaces in XML 1.0 (Third Edition) and 1.1 (Second Edition) | XML 1.1 is rarely used, so its support must cost XML 1.0 documents (nearly) nothing, see [XML 1.1](#xml-11). A document labelled 1.1 is parsed by the rules of XML 1.1 (can be switched off: `XmlParserSettings.setXml11Enabled`, SAX feature `xml-1.1`); any other 1.x is processed as 1.0, as XML 1.0 5th edition section 2.8 requires. |
| Pure Java 21, no runtime dependencies | The parser must be usable as a drop-in JAXP implementation anywhere. jspecify and ph-annotations are `optional` (annotations only); ph-commons is used in tests only. |
| JAXP (`SAXParserFactory`, `DocumentBuilderFactory`, `XMLInputFactory`) as the public API | Applications switch parsers without code changes. |
| Replacing the JDK default is opt-in (`ph-xml-parser-jaxp-services`) | Adding `ph-xml-parser-core`/`ph-xml-parser-dom` to a class path must not silently change the parser that other libraries get from `SAXParserFactory.newInstance ()`. |
| The W3C XML Conformance Test Suite is a 100 % gate | All 2,272 applicable tests (XML 1.0 5th edition, XML 1.1, both Namespaces recommendations) pass in all eight modes (SAX/StAX, fast/compact, non-validating/validating), including the canonical output comparisons. There is no accepted-failure list. |
| Not supported: Unicode normalisation checking of XML 1.1 (optional, section 2.13); XInclude only for SAX and DOM, without the `xpointer()` scheme | See [XInclude](#xinclude). |

## One pull scanner for SAX and DOM

`XmlScanner.next ()` returns int tokens (`START_ELEMENT`, `CHARACTERS`, `END_ENTITY`, ...) and accessors give the data
of the current token. The SAX reader (`PhXmlXMLReader`) and both DOM builders (`FastDomBuilder`,
`CompactDomBuilder`) are loops over this scanner.

* **Why:** one implementation of the language for all APIs (there is exactly one place where XML is recognised), and
  no intermediate event objects or pipeline stages between scanning and tree building, unlike the Xerces XNI
  pipeline. The DOM builders read directly from the scanner's buffers.
* **Character data is zero copy:** the scanner hands out a range of its input buffer, valid until the next `next ()`.
  SAX passes this range directly to `characters`. A text chunk ends at the end of the buffer, so SAX may receive one
  text node in several `characters` calls (allowed by SAX).
* **Attribute values are lazy:** all values of an element are normalised into one `TextBuffer`; a `String` is only
  created when the application asks for the value.
* **Price:** the scanner class is large (state machine plus namespace processing plus validation hooks in one place).
  This is accepted for the benefit of a single hot loop that the JIT can optimise as a whole.

## Input: buffers and entity frames

* The current entity's characters live in one `char []` (`m_aBuf`, `m_nPos`, `m_nEnd` in `AbstractScannerBase`).
  `fill ()` moves the unread part to the front, grows the buffer only if a single token does not fit, and reads more.
* **Invariant:** any buffer index kept across a `fill ()` must be the mark (`m_nMark`); `fill ()` keeps everything
  from the mark on. This keeps the hot loops free of index adjustments.
* Entities are a stack of `InputFrame`s (document, external subset, each expanded entity). While a frame is current,
  its state lives in the scanner's fields, so the hot loop never goes through the frame object.
* **Internal entities are scanned in place:** the replacement text `char []` of an internal entity becomes the frame's
  buffer; it is never modified (line end normalisation in place only happens in frames that read from a `Reader`).
  This avoids copying replacement text on every reference.
* Buffers are reused between parses of the same parser instance (spare character and byte buffers; a character
  buffer larger than 1 MB is not kept).

## Names: symbol table

* `SymbolTable` maps the characters of a name to one `XmlName` per distinct name, without creating a `String` for a
  name already seen. The scanner computes the hash while it reads the name, so a lookup is one bucket walk and one
  array compare.
* `XmlName` holds the qualified name, prefix and local part, computed once and interned: names (and, via a second
  symbol table, namespace URIs) are compared by identity everywhere, including in the DOM builders and the DTD
  validator.
* The table is kept between parses as long as it is not larger than a flavour specific limit, which bounds the memory
  of a reused parser.

## Character classes

* `XmlChars` has an ASCII flag table and bit sets for the Basic Multilingual Plane for the name rules of the 5th
  edition.
* The name rules of the 4th edition (Appendix B, `EXmlNameRules.FOURTH_EDITION`) are an opt-in for users who need the
  JDK parser's acceptance of names: a second pair of bit sets, built from the ranges of productions [85] to [89]
  as the specification lists them.
  Both rules agree on ASCII, so the inline ASCII path of name scanning is the same for both; only the path for other
  characters reads the rules (those of the settings, in an XML 1.1 document always the 5th edition, whose name rules
  are those of XML 1.1).
  `XmlName` keeps the QName check under both rules, because the symbol table outlives a change of the settings.
  `NameRulesTest` compares the acceptance with the JDK for every character of the Basic Multilingual Plane.
* The hot loops for text and attribute values use two 64K entry tables (`TEXT_STOP`, `ATTR_STOP`): one array load per
  character decides whether the character can simply be taken or needs attention (`<`, `&`, `]`, CR, invalid
  characters, surrogates, ...). 128 KB of tables are a good price for a branch-poor loop over every character of the
  document.

## XML 1.1

XML 1.1 support must not slow down XML 1.0 documents.
Everything that differs is decided once per document, after the XML declaration, and kept out of the hot loops:

* **One flag per document:** `AbstractScannerBase.m_bXml11` is set after the XML declaration of the document entity
  (version "1.1" and `XmlParserSettings.isXml11Enabled`, default on).
  The rules of XML 1.1 then apply to all entities of the document, also to XML 1.0 external entities (XML 1.1
  section 4.3.4).
* **Line ends (NEL, LSEP, CR NEL) are normalised in `fill ()`:** for the frames of an XML 1.1 document, after the XML
  or text declaration of the entity (NEL and LSEP are not recognised before, section 2.11), `fill ()` rewrites the
  newly read characters in place: CR LF, CR NEL, CR, NEL and LSEP each become one LF.
  A CR at the end of a chunk is remembered in the frame, so that an LF or NEL at the start of the next chunk is
  dropped.
  The scanner after it sees only LF, so none of its line end code changed; an XML 1.0 document pays one boolean check
  per `fill ()`.
* **Restricted characters through other stop tables:** #x7F-#x9F may only occur as character references in XML 1.1.
  The text and attribute loops take their stop table once per call: `XmlChars.TEXT_STOP`/`ATTR_STOP` for XML 1.0,
  otherwise the tables of `Xml11Chars`.
  Those are in a class of their own, so that their 256 KB are only created when the first XML 1.1 document is
  parsed.
  The restriction applies to text read from an entity only: the replacement text of an internal entity can contain
  every character but #x0, as control characters can only get into it through character references.
  So there are two pairs of XML 1.1 tables, one for frames with a reader and one for replacement text.
* **Comments, PIs and CDATA sections:** their fast runs stop at characters below #x20 or from #xD800 on; in an XML 1.1
  document from #x7F on (one local computed per call), and the slow path (`readCheckedCodePoint`) decides.
  Non-ASCII text in comments and PIs of XML 1.1 documents is therefore slower, which does not matter in practice.
* **Character references:** `isCharRefValue` accepts the characters of XML 1.1 (#x1-#x1F included) in an XML 1.1
  document; it is not on a hot path.
* **Namespaces in XML 1.1:** `xmlns:p=""` undeclares the prefix.
  The binding is kept with the URI "" (as for the default namespace), and the lookup treats "" of a prefix as
  unbound; XML 1.0 documents never bind a prefix to "".
* **Not done:** Unicode normalisation checking (optional in XML 1.1 section 2.13), so the SAX feature
  `unicode-normalization-checking` stays `false`.

## Encodings

* Detection follows XML 1.0 Appendix F (byte order marks, `<?xml` in the UTF-16/UTF-32/EBCDIC families, then the
  encoding declaration). The detector only extracts the encoding name; the scanner checks the syntax of the
  declaration when it reads it again from the decoded characters, so there is one parser for the declaration.
* UTF-8, UTF-16, ISO-8859-1 and US-ASCII have hand written readers. **Why:** the JDK `CharsetDecoder` path adds a
  `ByteBuffer`/`CharBuffer` layer and copies, and it is not strict enough for XML by default.
  * `Utf8Reader` is strict (overlong forms, encoded surrogates, values above U+10FFFF and truncated sequences are
    errors). Short runs of ASCII (up to 16 bytes) are copied byte by byte; a longer run goes through the array loop
    of the JDK's US-ASCII `CharsetDecoder`, used only for ASCII: it finds the end of the run and widens it with two
    vectorised intrinsics (`countPositives`, `inflate`), which beat the former `long` view check plus widening
    loop (hotspot profile of 2026-12-23).
  * The readers adopt the byte buffer that detection already filled: no bytes are copied, and a parser reuses one byte
    buffer for all its documents.
* Every other charset the JDK knows goes through `CharsetDecodingReader` (a `CharsetDecoder` that reports malformed
  and unmappable input as errors). These encodings are rare, so correctness was preferred over speed there.

## System identifiers

System identifiers are URI references (XML 1.0 4.2.2). Characters a URI may not contain (spaces, non-ASCII, ...)
are escaped as %HH of their UTF-8 bytes, then the reference is resolved against the base URI with the algorithm of
RFC 3986 section 5.2 (`UriHelper`). `java.net.URI` only checks the syntax: it implements the older RFC 2396, which
resolves empty and query-only references, ".." above the root and empty authorities differently. Without a base, or
with a relative one, the current directory is the base; a "jar:" base is resolved on the path after "!/".

## DTD: correctness first

DTD support exists mainly to pass the conformance suite; in practice XML Schema (and possibly RELAX NG) is used for
validation. Therefore the DTD code (`AbstractDtdScanner`, `com.helger.xmlparser.dtd`) is a cold path written for
correctness with plain collections.

* Complete: internal and external subset, parameter entities, conditional sections, attribute defaults and
  normalisation, notations, unparsed entities, and in validating mode every validity constraint.
* Content models are Glushkov position automata, made deterministic on demand (subset construction only for the states
  that are actually reached, cached). Non-deterministic content models are matched correctly as well.
* XML Schema validation goes through JAXP `setSchema`: SAX validates while parsing through the schema's
  `ValidatorHandler`; DOM validates the finished tree (so the tree gets no schema default values). The schema
  implementation is the one that created the `Schema` (usually the JDK's).

## Two flavours

`EParserFlavour` selects how memory is traded for speed. Both flavours read exactly the same language and report the
same events.

| | FAST | COMPACT |
|---|---|---|
| Character buffer | 64K characters | 4K characters (grows only for a single larger token) |
| Byte buffer | 64 KB | 4 KB |
| Symbol table | capacity 1,024, kept up to 16K names | capacity 128, kept up to 1,024 names |
| DOM | mutable object tree (`FastDocument`) | read-only array tree (`CompactDocument`) |

## Fast DOM

Complete, mutable DOM Level 3 Core, optimised for building and walking.

* A node has three references: owner (parent, owner element of an attribute, or owner document), next sibling,
  previous sibling. The previous sibling of the first child is the last child, so a parent only needs its first
  child and `appendChild` is O(1).
* One shared immutable `FastName` per distinct name (qualified name, prefix, local name, namespace URI), cached in the
  document: a node needs one field for its name.
* Attributes are an array in the element; user data lives in one document-level `IdentityHashMap`, so nodes without
  user data pay nothing for it.
* One document-wide modification counter invalidates the child index cache, the live `getElementsByTagName` lists and
  the ID map. Every mutation must increment it.
* `internal*` methods are unchecked fast paths used only by `FastDomBuilder`.

## Compact DOM

Read-only DOM for documents that are kept in memory and read selectively.

* The tree is stored in parallel arrays in document order, like Saxon's TinyTree, with **13 bytes per node**:
  * a kind byte with flags (has children, element content whitespace);
  * "next": the next sibling, or for the last child `-1 - parent`. There is no parent array: the parent is found by
    following the next links to the last sibling. Node objects cache their parent index, which is known whenever a
    node is reached from its parent or a sibling (the usual DOM walk), so only nodes found otherwise (e.g. through
    `getElementsByTagName`) pay the walk, once;
  * "alpha": the first attribute of an element (-1 for none), or the start of character data and PI data in the
    character store;
  * "beta": the name code of an element, entity reference or PI, or the length of character data.
  The first child of a node is the next index (has-children flag). Attributes have their own arrays; the last
  attribute of an element carries a flag, so no attribute count is stored. The data lengths of processing
  instructions (rare) are in a small side table.
* **Indentation is not stored as text:** a text node of only newlines followed by only spaces or only tabs (the
  indentation of pretty printed documents, about half of all text nodes in typical data) is stored as a code in
  "alpha" (number of newlines, spaces or tabs) and takes no room in the character store.
* The measurements before and after this layout (earlier: parent array, separate name array and attribute count,
  indentation in the store): 37 % less memory for the 20 MB invoice (28.1 to 17.8 MB, JOL), 35 % for the 2 MB
  records document.
* All text and attribute values live in one character store that is **Latin-1 bytes until the first other
  character**, then it is inflated to `char []` (the same idea as the JDK's compact strings).
* **Read-only:** every modifying method throws `NO_MODIFICATION_ALLOWED_ERR`, creating nodes `NOT_SUPPORTED_ERR`,
  cloning is not supported. Mutable copies are made by importing into a document from `newDocument ()` or
  `getImplementation ()`, which always give a mutable fast DOM. **Why:** a mutable array tree needs either gaps or
  a fallback to objects, which would cost the memory the flavour is made to save.
* **Node identity:** DOM code relies on `==` for nodes (and `isSameNode`). Node objects are created on demand and
  cached per index, so the same node is always the same object.
  * **Price:** after a full traversal every node object exists (24 bytes each), and the compact DOM grows to two to
    three times its initial size, still below the fast DOM. Saxon's TinyTree stays small because its API does not
    promise identity of node objects. The compact DOM is therefore the right choice for documents that are kept and
    only partly navigated (e.g. XPath-like access to some values); for full walks the fast DOM is faster.

## StAX

`PhXmlXMLStreamReader` is a third loop over the pull scanner (module `ph-xml-parser-stax`); `PhXmlXMLEventReader`
creates event objects from it through an `XMLEventAllocator`. Only reading is supported, there is no `XMLStreamWriter`.

| Decision | Reason |
|---|---|
| The scanner tokens map directly to StAX events; text is a range of the scanner's buffer | StAX is a pull API like the scanner: no buffering of events, zero copy text as with SAX. Coalescing copies into an own buffer and keeps the token after the text as pending. |
| Where the StAX javadoc leaves the behaviour open, the JDK's behaviour is used (determined by probing the JDK 21 implementation) | Code written against the JDK's StAX keeps working: CDATA as CHARACTERS unless `report-cdata-event` is set, element content white space as SPACE also without validation, an internal entity as one ENTITY_REFERENCE with the replacement text as text, external entities expanded also when references are not replaced, coalescing replaces entity references whatever `IS_REPLACING_ENTITY_REFERENCES` says, an empty CDATA section is an empty text event (joined to the text around it when coalescing), no version without an XML declaration (also in the `StartDocument` event), a null URI for `xmlns=""`, the DTD event text as written, the `javax.xml.stream.entities`/`notations` properties, exception messages with "ParseError at [row,col]". `StaxPropertyTest` compares random documents with the JDK's StAX reader. |
| `IS_VALIDATING` is supported | The scanner validates anyway; validity errors go to the `XMLReporter` (type "ERROR"), without reporter the first one is thrown. The JDK rejects the property. |
| Factory properties for limits, flavour and `accessExternalDTD` go through an internal `PhXmlXMLReader` | The same names and values as for SAX, mapped in one place. |
| `SUPPORT_DTD=false` reads the internal subset for well-formedness only (`XmlParserSettings.setProcessDtd (false)`) | As with the JDK: the DTD event is still reported, no declaration takes effect, no external part is read. |
| Streams and readers of the caller are never closed | The `XMLStreamReader.close ()` javadoc: "does not free the underlying input source". What the reader opens itself (system IDs, entities) is closed at the end, on an error and on `close ()`. |
| The `XMLResolver` result may be an `InputStream`, a `Reader`, a `URL` or a `StreamSource` | The StAX javadoc allows these; other results (and `null`) fall back to the default resolution. |
| A reader gives its scanner back at END_DOCUMENT; the next reader of the same thread and factory configuration reuses it (buffers, symbol tables, element and attribute arrays) | StAX has no way to reuse a reader, so every document gets a new one; building a scanner (64K chars plus 64 KB of bytes in the fast flavour) cost more than parsing a 5 KB document (18 µs instead of 8 µs, 215 KB allocated per parse). The pool is one softly referenced idle scanner per thread in the configuration object, which the factory drops on every property change, so a scanner always has the settings of its reader. Only at END_DOCUMENT: then no getter reads the scanner any more; after `close ()` before the end or after an error the getters of the last event still do. Woodstox and Aalto recycle their buffers and symbol tables the same way. |
| `Location.getCharacterOffset ()` is always -1 | The scanner counts lines and columns only; counting characters would cost in the hot loop. |

## XInclude

`XIncludeScanner` (package `com.helger.xmlparser.xinclude`) is a subclass of `XmlScanner` that replaces the
`xi:include` elements of its document by what they include. SAX and both DOM builders use it instead of `XmlScanner`
when XInclude is switched on, without any change of their own.

| Decision | Reason |
|---|---|
| A subclass of the scanner, not a filter in front of SAX and DOM | The DOM builders read the scanner directly, there is no event pipeline to put a filter into. One subclass serves SAX and both DOMs. |
| `XmlScanner` lost `final`; the subclass is created through a static factory method with return type `XmlScanner` and only when XInclude is on | As long as `XIncludeScanner` is not loaded, class hierarchy analysis sees one implementation of every accessor and the JIT keeps inlining them; the factory method keeps the verifier from loading the class for the callers. Checked with `-verbose:class`: SAX and DOM parses without XInclude do not load it. |
| An included XML document is read by a child `XIncludeScanner`; its tokens are handed out as the tokens of the parent, every accessor forwards to the scanner of the current token | Recursion (includes in included documents) for free; the child shares the name and URI symbol tables (new protected constructor of `XmlScanner`), so names and URIs still compare by identity in the DOM builders. The child leaves trimming the tables to the owner. |
| The `xpointer` is evaluated while the included document is read: only shorthand pointers and the `element()` scheme | Both identify one element by what has been read so far (IDs from the DTD or `xml:id`, element counts per depth), so nothing has to be buffered. `xpointer()` needs the whole tree; a part of an unsupported scheme is skipped with a warning, as the XPointer Framework requires, which makes the include a resource error (the fallback is used). A pointer with several parts is evaluated part by part, re-reading the document for the next part (nothing was handed out before the first part identified something). |
| The `xpointer` of a reference to another document is evaluated on the acquired infoset: the child scanner processes its own includes everywhere and the pointer is matched on its result tokens. An intra-document reference is evaluated on the source infoset; only the selected element is processed, so a selected `xi:include` is replaced by what it includes | XInclude 4.2 ("xi:include elements in this infoset are recursively processed to create the acquired infoset. For an intra-document reference [...] the source infoset is used"). Required by the W3C XInclude suite (eduni-2, harold-02, harold-34, harold-95, Nist-include-17). A missing resource without fallback anywhere in the included document is therefore a fatal error, also outside of the selected element, and inclusion loops there are detected. |
| A reference to the including document itself (no or empty `href`) reads the document again from its system ID | A streaming processor cannot look back; the JDK gives up with a resource error. Without a system ID it is a resource error here too. The inclusion loop check (location plus xpointer along the chain of includers) stops a document from including itself endlessly. |
| The top element of an XML include gets the namespace declarations it inherits in its document, where they differ from the include parent (`xmlns=""` if needed) | The ancestors that declared them are not part of the result. SAX gets them as prefix mappings, the DOM as attributes. The JDK does the same for prefixes, but does not undeclare a default namespace. |
| `xml:base` fix-up values are relative to the base URI of the include parent (`UriHelper.relativize`) | As the JDK and the expected results of the W3C XInclude suite do. An `xml:base` of the included element is replaced by the combined value. |
| Text includes are read completely and handed out as one character token, without line end normalisation; a leading U+FEFF is dropped as byte order mark except in UTF-16LE/BE and UTF-32LE/BE | XInclude 4.3: in the encodings with a fixed byte order U+FEFF is a character (the JDK drops it there too, W3C test imaq-pex6-04 keeps it). The encoding follows XInclude 4.3: charset of the content type, XML rules for XML media types, the `encoding` attribute, UTF-8. Undecodable bytes or an unknown encoding are a resource error, characters that are not XML characters a fatal error. |
| Each document is DTD-validated on its own, before inclusion; `setSchema` validates the result | As Xerces: the validator of the schema sees the SAX events after the inclusion. |
| `ACCESS_EXTERNAL_DTD` also restricts included resources, deliberately unlike the JDK | XInclude opens files and URLs named in the document just like an external DTD does; a restriction that only covers DTDs would leave the same door open. The rule is the one of `AbstractScannerBase.openExternal`: it applies to what the parser opens itself, not to an input source the entity resolver supplies (an empty one is an error, as for entities). A denied access is a resource error, so `xi:fallback` applies; without a fallback it is a fatal error that names the property. |
| Unparsed entities and notations of included documents are not reported | As the JDK; an optional feature of the specification. |

## Security defaults

* The JDK's limits and defaults apply (entity expansion count, entity sizes, attributes per element, element depth,
  external access "all"), including the `jdk.xml.*` system properties and the Oracle property names, so existing
  configurations keep working.
* Exception: the maximum name length is 100,000 characters instead of the JDK's 1,000, because the JDK's value rejects
  valid documents of the W3C suite.

## Compatibility with the JDK parser

Where the specifications leave a choice, ph-xml-parser does what the JDK parser does, so it can replace it without surprises
(e.g. built-in entities like `&lt;` are reported to a `LexicalHandler` as entity boundaries, as the JDK does). Where
the JDK deviates from the specifications, ph-xml-parser follows the specifications; these cases are listed in
[jdk-differences.md](jdk-differences.md).

## Benchmark tool for user files

`ph-xml-parser-bench` (module `ph-xml-parser-benchmark`) lets anyone measure the parsers on their own documents, so
that the performance claims can be checked against real data, not only the generated documents of `BenchData`.

* **One list of parsers.** `ParseTargets` names every target as `api:implementation` and knows its availability and
  library version; the parsers are created by the factories of the JMH benchmarks and do the work of `Workloads` /
  `TreeModels`. A new parser is added there once and is then part of the tool; the `@Param` lists of the JMH
  benchmarks still have to be extended by hand (annotation values must be constants).
* **JMH, one forked JVM per target.** In one JVM the JIT profile collected for one parser can slow down the next one
  (profile pollution of shared code such as the JAXP and `java.io` paths); a fork per target avoids that. JMH gives the forks,
  warm-up, the confidence interval and the GC profiler. The tool drives JMH from code (`Runner.runSingle` per target
  and file, `UserFileBenchmark` with the parameters `target`, `file` and `blockExternal`), so that it can report
  progress and keep running when one target fails. The default preset has five measurement iterations: with three,
  the 99.9 % interval of JMH (Student's t = 31.6) is too wide to mean anything.
* **Check before measuring.** Every target parses each file once in the tool's JVM. Errors are reported instead of
  measured; the counts (elements, attributes without namespace declarations, text characters) are compared within
  each API only (the APIs legitimately differ), and the reference is the result most targets share, not the JDK: the
  JDK's StAX reader does not report DTD default attributes, so taking it as the reference would flag the correct
  readers.
* **External entities off by default.** The parsers handle external DTDs differently (the JDK loads them even when not
  validating, MXParser never does). By default every external DTD and entity is resolved to empty content through the
  standard hooks (`EntityResolver`, `XMLResolver`), which needs no network and treats all parsers alike;
  `--external on` keeps each parser's default.
* **Plain JDK report writers.** Text, Markdown, JSON and XML (`XMLStreamWriter` of the JDK, with an XSD) are written
  without additional libraries; the library versions come from a properties file filtered by Maven, because the
  shaded jar has no manifests of the libraries.

## Testing strategy

* **Conformance:** the W3C suite in eight modes, 100 % gate (module `ph-xml-parser-conformance`, `mvn verify -Pconformance`).
* **Differential property tests** (ph-unittest-property): random documents must give the same SAX events / DOM trees /
  StAX events as the JDK parser; damaged documents must be rejected as the JDK rejects them (minus the documented JDK deviations).
  Random XML 1.1 documents (NEL, LSEP and CR NEL line ends, character references to control characters, prefix
  undeclarations) too, where the JDK's XML 1.1 support has more bugs than its XML 1.0 support.
* **Invariance properties:** the same events for buffer sizes down to one character, input arriving one byte at a time,
  17 encodings and both flavours. These target the buffer invariant and the entity frames, the most error-prone parts.
* **Reference model properties:** expectations computed by the test from the specification text, independent of the
  parser and the JDK: encoding detection (XML 1.0 4.3.3 / Appendix F), entity expansion in content and attribute
  values with the expansion and size limits (4.4, 4.5, 3.3.3), element depth / attribute count / name length limits,
  attribute value normalisation of tokenized types (3.3.3), URI resolution (4.2.2 escaping, RFC 3986 section 5),
  namespace scoping and namespace well-formedness, the `Attributes2` view of a start tag, ID/IDREF validation,
  `DeclHandler`/`DTDHandler` events (also with parameter entities) and attribute defaults. A property that shows an
  open bug stays as its own `@Ignore`d method until the fix.
* **Robustness:** random bytes and damaged documents (inserted markup, byte edits, several encodings) end with a
  `SAXException` or `IOException` within a timeout, never with another exception.
