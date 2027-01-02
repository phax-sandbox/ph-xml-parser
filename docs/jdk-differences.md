# Differences between ph-xml-parser and the JDK parser

ph-xml-parser follows XML 1.0 (Fifth Edition), XML 1.1 (Second Edition), Namespaces in XML 1.0 (Third Edition) and 1.1
(Second Edition), SAX 2.0.2 and DOM Level 3 Core. The
JDK's built-in parser (a Xerces fork) differs in the points below. All of them were found by the property based
tests (`SaxPropertyTest`, `CompactDomPropertyTest`), which compare ph-xml-parser with the JDK on random and damaged
documents; the tests exclude exactly these cases.

## Documents ph-xml-parser rejects and the JDK accepts (JDK leniencies)

| Case | Rule |
|---|---|
| No white space between two attribute definitions of an ATTLIST, e.g. `'two'fix CDATA ...` | XML 1.0 production [53] `AttDef ::= S Name S AttType S DefaultDecl` |
| Element or attribute name starting with a colon (`<:a>`, `:b="1"`) in namespace aware mode | Namespaces in XML: production `QName` |
| Colon in a processing instruction target, entity or notation name in namespace aware mode | Namespaces in XML, section 7 |

## Documents ph-xml-parser accepts and the JDK rejects

| Case | Rule |
|---|---|
| Names with characters that are name characters only in the 5th edition (e.g. U+07E9, U+0E01 as start character, supplementary characters) | XML 1.0 5th edition, productions [4] and [4a]; the JDK implements the 4th edition rules. Not with the property `PROPERTY_NAME_RULES` set to `FOURTH_EDITION`: then exactly the JDK's names are accepted |
| `<?xml version="1.2"?>` (any 1.x other than 1.0) | XML 1.0 5th edition, section 2.8: process as 1.0 |
| Undeclared entity in an attribute value of a document whose internal subset has parameter entity references (not standalone) | XML 1.0 section 4.1, WFC/VC Entity Declared: a validity error only, as in content |
| XML 1.1: a reference to a general entity in an attribute value (`<a x="&e;"/>`, also in the replacement text of an entity); the JDK reports "The entity was referenced, but not declared" | XML 1.1 section 3.1, production [10] `AttValue` |
| XML 1.1: a processing instruction without data but with white space after the target (`<?pi ?>`) as the very last thing of the document; the JDK reports "XML document structures must start and end within the same entity" | XML 1.1 production [16] `PI` |

## Different events or trees

| Case | ph-xml-parser | JDK |
|---|---|---|
| Processing instructions in the DTD | reported to `ContentHandler.processingInstruction` between `startDTD` and `endDTD` (as `LexicalHandler` describes, and as the W3C test suite's canonical outputs expect) | not reported |
| End of an internal entity whose replacement text contains a nested reference | `endEntity` after the last character of the entity | `endEntity` too early: text after the nested reference is reported after it |
| DOM with `setExpandEntityReferences (false)` | entity reference nodes contain the expansion (DOM spec) | entity reference nodes are empty and their content is missing from the tree |
| DOM `textContent` of an element with element content white space | included (DOM Level 3) | left out |
| `Document.getInputEncoding ()` for a character stream | `null` | "UTF-16" |
| XML 1.1 without namespace processing: a literal TAB in an attribute value | a space (section 3.3.3) | kept as TAB (LF and NEL do become spaces) |
| System ID of an entity or notation declaration with `resolve-dtd-uris` (the default), e.g. `images\repository\a.jpg`, `my file.jpg`, `ä.jpg` | made absolute with the characters as written (XML 1.0 section 4.2.2 escapes only to retrieve the resource) | left relative if it is no URI reference (backslash, non-ASCII); a space escaped as `%20` |

## StAX

The StAX javadoc leaves much open; there ph-xml-parser does what the JDK's `XMLInputFactory.newDefaultFactory ()` does.
It differs in these points:

| Case | ph-xml-parser | JDK |
|---|---|---|
| `IS_VALIDATING` | DTD validation; validity errors go to the `XMLReporter` | `IllegalArgumentException` when set to `true` |
| External DTD subset that cannot be read (not validating) | `XMLStreamException` (as with SAX) | goes on without it; the DTD event text gets a placeholder |
| Reference to an undeclared entity when references are not replaced | fatal error (WFC Entity Declared) | ENTITY_REFERENCE event with text `null` |
| `close ()` and the end of the document | the caller's `InputStream`/`Reader` stays open (`close ()` javadoc) | closed |
| `XMLResolver` returning a `Reader`, `URL` or `StreamSource` | used | ignored (only an `InputStream` is used) |
| Attribute names when not namespace aware | the qualified name (`p:x`) as local name, prefix "" | split at the colon |
| `isWhiteSpace ()` on a SPACE event | `true` | `false` |
| Attributes defaulted from the DTD (XML 1.0 section 3.3.2) | reported for every element (`isAttributeSpecified ()` is `false`) | only reported for elements in the replacement text of an entity |
| Namespace errors of a defaulted attribute (unbound prefix, no qualified name) | fatal error (as the JDK's SAX parser) | not detected outside entity replacement text, as the attribute is not added |
| DTD event text with `SUPPORT_DTD=false` or parameter entity references | the document type declaration as written | partly replaced |
| `Location.getCharacterOffset ()` | always -1 | the character offset |
| `XMLEventReader.getElementText ()` over a reference to an external entity that is not read (not replacing, no external entities) | the entity adds nothing (it has no replacement text) | the absolute system ID of the entity is added as if it were text |
| XML 1.1: namespace declarations with namespace processing | namespaces only, as for XML 1.0 | also reported as attributes in the namespace `http://www.w3.org/2000/xmlns/` |
| XML 1.1: encoding and standalone declaration | `getCharacterEncodingScheme ()`, `standaloneSet ()` and `isStandalone ()` as declared | `null`, `false`, `false` |
| XML 1.1 with `IS_NAMESPACE_AWARE` set to `false` | names are not checked for namespaces | namespaces are processed anyway: an unbound prefix is an error |

## XInclude

Checked against the JDK 21 `SAXParserFactory`/`DocumentBuilderFactory` with `setXIncludeAware (true)`. Where the
specification leaves a choice ph-xml-parser does what the JDK does: both fix-ups on by default, resource errors
reported as warnings, an `EntityResolver2` called with name and public ID `null`, unparsed entities and notations of
included documents not reported, text includes without line end normalisation, an invalid `href` (bad percent
encoding) as fatal error. It differs in these points:

| Case | ph-xml-parser | JDK |
|---|---|---|
| Shorthand pointer to an `xml:id` attribute | identifies the element | resource error |
| Reference to the including document (no or empty `href`, with `xpointer`) | the document is read again from its system ID | resource error (a streaming processor cannot access it) |
| Included element in no namespace below an include parent with a default namespace | prefix mapping `""` to `""` (`xmlns=""` in the DOM) | no undeclaration: the SAX events put the element into the default namespace when serialised |
| Included top element with an own `xml:base` | the fix-up value combines both (`sub/deeper/`) | the own value is kept (`deeper/`): wrong base URI |
| `parse="text"` with an `xpointer` attribute | fatal error (XInclude 3.1) | the `xpointer` is ignored |
| Text include whose first character is U+FEFF in UTF-16LE, UTF-16BE, UTF-32LE or UTF-32BE | the character is kept (XInclude 4.3: a byte order mark only in UTF-8, UTF-16 and UTF-32) | dropped |
| `xml:lang` or `xml:base` of an element that ended before the element an `xpointer` selects (a preceding sibling, also one an inclusion put there with its fix-up attributes) | not in scope: the fix-ups use the language and base URI the selected element really has (XInclude 4.5.5, 4.5.6) | taken over by the selected element: `xml:lang="en"` on an element without language, no `xml:lang=""` where one is needed, the `xml:base` of the other document |
| `ACCESS_EXTERNAL_DTD` excludes the protocol of an included resource the parser opens itself | resource error naming the property (the fallback is used; without one a fatal error); a resource the entity resolver supplies is not restricted, as for entities | not restricted: the resource is included |
| `Locator` while included content is reported | the location in the included document | for an include of a whole document a location in the including document |

## Kept for compatibility (the specifications leave the choice open)

- References to the predefined entities (`&lt;` etc.) are reported with `startEntity`/`endEntity` to a lexical handler,
  as the JDK does. The DOM builders do not create entity reference nodes for them (neither does the JDK).
- `Attributes.getLocalName (i)` returns the qualified name when namespace processing is off.
- `getElementsByTagNameNS ("*", "*")` also matches elements of namespace unaware documents.
- The entity expansion and size limits use the JDK 21 defaults; the name length limit is 100,000 characters (the
  JDK's 1,000 rejects valid documents of the W3C test suite).
