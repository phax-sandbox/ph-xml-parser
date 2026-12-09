# Differences between ph-xml-parser and the JDK parser

ph-xml-parser follows XML 1.0 (Fifth Edition), Namespaces in XML 1.0 (Third Edition), SAX 2.0.2 and DOM Level 3 Core. The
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
| Names with characters that are name characters only in the 5th edition (e.g. U+07E9, U+0E01 as start character, supplementary characters) | XML 1.0 5th edition, productions [4] and [4a]; the JDK implements the 4th edition rules |
| `<?xml version="1.2"?>` (any 1.x other than 1.0) | XML 1.0 5th edition, section 2.8: process as 1.0 |
| Undeclared entity in an attribute value of a document whose internal subset has parameter entity references (not standalone) | XML 1.0 section 4.1, WFC/VC Entity Declared: a validity error only, as in content |

## Different events or trees

| Case | ph-xml-parser | JDK |
|---|---|---|
| Processing instructions in the DTD | reported to `ContentHandler.processingInstruction` between `startDTD` and `endDTD` (as `LexicalHandler` describes, and as the W3C test suite's canonical outputs expect) | not reported |
| End of an internal entity whose replacement text contains a nested reference | `endEntity` after the last character of the entity | `endEntity` too early: text after the nested reference is reported after it |
| DOM with `setExpandEntityReferences (false)` | entity reference nodes contain the expansion (DOM spec) | entity reference nodes are empty and their content is missing from the tree |
| DOM `textContent` of an element with element content white space | included (DOM Level 3) | left out |
| `Document.getInputEncoding ()` for a character stream | `null` | "UTF-16" |

## Kept for compatibility (the specifications leave the choice open)

- References to the predefined entities (`&lt;` etc.) are reported with `startEntity`/`endEntity` to a lexical handler,
  as the JDK does. The DOM builders do not create entity reference nodes for them (neither does the JDK).
- `Attributes.getLocalName (i)` returns the qualified name when namespace processing is off.
- `getElementsByTagNameNS ("*", "*")` also matches elements of namespace unaware documents.
- The entity expansion and size limits use the JDK 21 defaults; the name length limit is 100,000 characters (the
  JDK's 1,000 rejects valid documents of the W3C test suite).
