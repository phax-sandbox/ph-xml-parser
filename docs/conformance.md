# Running the W3C XML Conformance Test Suite

ph-xml-parser is tested against the W3C XML Conformance Test Suite, version 20130923 (xmlts20130923). The suite is
not part of this repository; download it once and point the build at it.

## 1. Get the suite

The archive (about 640 KB) unpacks into a folder named `xmlconf` that contains the catalogue `xmlconf.xml`.
By default the build looks for it in `../../git-thirdparty/xmlconf`, seen from the root of this repository:

```bash
mkdir -p ../../git-thirdparty
cd ../../git-thirdparty
curl -LO https://www.w3.org/XML/Test/xmlts20130923.tar.gz
tar xzf xmlts20130923.tar.gz        # creates ./xmlconf
```

Any other location works too: pass it as `-Dxmlparser.xmlconf.dir=/path/to/xmlconf` (the folder that contains
`xmlconf.xml`).

## 2. Run it

From the root of this repository (JDK 21):

```bash
mvn verify -Pconformance                     # default location
mvn verify -Pconformance -Dxmlparser.xmlconf.dir=/path/to/xmlconf
```

The profile runs `XmlConformanceIT` in the module `ph-xml-parser-conformance` with the Maven failsafe plugin; the
other modules are built in the same run. Without `-Pconformance` the suite is not run, so a normal `mvn install` does
not need it. If the suite is not found, the test fails with "The W3C XML test suite is missing" and the path it
looked at.

## 3. What is checked

* Every test of the catalogue that applies to XML 1.0 Fifth Edition is run in every mode: the SAX parser and the
  StAX stream reader, each in both flavours, non-validating and validating (eight modes). Tests for XML 1.1 or Namespaces 1.1, or only for editions 1 to 4 of XML
  1.0, are counted as "not applicable".
* `not-wf` tests must be rejected with a fatal error.
* `valid` tests must be accepted, without validity errors when validating. Where the suite has an expected output
  (`OUTPUT`, or `OUTPUT3` when validating), the canonical form of the parse result must match it.
* `invalid` tests must be accepted, and when validating at least one validity error must be reported.
* `error` tests may be accepted or rejected.
* In every mode a crash (any other exception) or a run longer than 20 seconds is a failure.
* The gate is 100 %: the build fails on any failing applicable test. The files
  `ph-xml-parser-conformance/src/test/resources/accepted-failures-nonvalidating.txt` and `...-validating.txt` (test
  IDs, one per line) would list accepted failures, but none is in use.

## 4. Results

One report per mode is written to `ph-xml-parser-conformance/target/conformance-<mode>.txt` (for example
`conformance-fast-validating.txt` for SAX, `conformance-stax-fast-validating.txt` for StAX). The first line is the
summary, for example:

```
fast-validating: run 2001, passed 2001, failed 0, not applicable 584
```

followed by the failing tests, if there are any: test ID, type and file, the description from the catalogue and
the reason.

## 5. The W3C XInclude test suite

XInclude is tested in the same way against the W3C XInclude test suite (XIncl20060927, 174 tests; one more is commented out in the catalogue):

```bash
cd ../../git-thirdparty
curl -LO https://www.w3.org/XML/Test/XInclude/XIncl20060927.zip
unzip XIncl20060927.zip             # creates ./XIncl20060927
```

Another location can be given with `-Dxmlparser.xinclude.dir=/path/to/XIncl20060927` (the folder that contains
`testdescr.xml`). `mvn verify -Pconformance` then also runs `XIncludeConformanceIT`, through SAX and DOM in both
flavours (four modes):

* `success` tests must be accepted, and the result must match the expected output of the suite. Both are compared
  as element trees: namespace URI and local name, attributes sorted, adjacent text merged, comments and processing
  instructions; namespace declarations and everything outside the document element are not compared. `xml:base`
  values and white space are compared as they are.
* `error` tests must be rejected with a fatal error.
* Not applicable: tests for the `xpointer()` scheme (not supported, as in the JDK), for unexpanded entities and for
  unparsed entities. The four tests that load documents from ibiblio.org only run with
  `-Dxmlparser.xinclude.network=true`.
* The gate is 100 % (151 of 151 applicable tests). Reports:
  `ph-xml-parser-conformance/target/xinclude-conformance-<mode>.txt`, summary line first.
