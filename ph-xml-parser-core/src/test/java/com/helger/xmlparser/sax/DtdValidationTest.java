/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlparser.sax;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Table driven tests of the validity constraints of XML 1.0 (Fifth Edition): every constraint has
 * an invalid document that must produce exactly the expected number of
 * {@link org.xml.sax.ErrorHandler#error(SAXParseException)} calls when validating and none when not
 * validating, and a valid counterpart that produces none.
 *
 * @author Philip Helger
 */
public final class DtdValidationTest
{
  /** System ID of the external subset that the documents may reference */
  private static final String EXT = "ext.dtd";
  private static final String SA = "<?xml version='1.0' standalone='yes'?>";

  /**
   * One validity constraint test case.
   */
  private static final class VcCase
  {
    private final String m_sName;
    private final String m_sInvalidDtd;
    private final String m_sInvalidDoc;
    private final int m_nErrors;
    private final String m_sMessage;
    private final String m_sValidDtd;
    private final String m_sValidDoc;

    /**
     * @param sName
     *        Validity constraint (and variant)
     * @param sInvalidDtd
     *        External subset for the invalid document, may be <code>null</code>
     * @param sInvalidDoc
     *        The invalid document
     * @param nErrors
     *        Number of expected errors
     * @param sMessage
     *        A part of the first error message
     * @param sValidDtd
     *        External subset for the valid document, may be <code>null</code>
     * @param sValidDoc
     *        The valid counterpart
     */
    VcCase (@NonNull final String sName,
            @Nullable final String sInvalidDtd,
            @NonNull final String sInvalidDoc,
            final int nErrors,
            @NonNull final String sMessage,
            @Nullable final String sValidDtd,
            @NonNull final String sValidDoc)
    {
      m_sName = sName;
      m_sInvalidDtd = sInvalidDtd;
      m_sInvalidDoc = sInvalidDoc;
      m_nErrors = nErrors;
      m_sMessage = sMessage;
      m_sValidDtd = sValidDtd;
      m_sValidDoc = sValidDoc;
    }
  }

  /** Collects errors; fatal errors are thrown by the parser anyway */
  private static final class ErrorCollector extends DefaultHandler2
  {
    private final List <String> m_aErrors = new ArrayList <> ();
    private final List <String> m_aWarnings = new ArrayList <> ();
    private final StringBuilder m_aIgnorable = new StringBuilder ();
    private final List <String> m_aSkipped = new ArrayList <> ();
    private final String m_sExtDtd;

    ErrorCollector (@Nullable final String sExtDtd)
    {
      m_sExtDtd = sExtDtd;
    }

    @Override
    public void error (final SAXParseException ex)
    {
      m_aErrors.add (ex.getMessage ());
    }

    @Override
    public void warning (final SAXParseException ex)
    {
      m_aWarnings.add (ex.getMessage ());
    }

    @Override
    public void ignorableWhitespace (final char [] aCh, final int nStart, final int nLength)
    {
      m_aIgnorable.append (aCh, nStart, nLength);
    }

    @Override
    public void skippedEntity (final String sName)
    {
      m_aSkipped.add (sName);
    }

    @Override
    public InputSource resolveEntity (final String sName, final String sPublicID, final String sBaseURI, final String sSystemID)
    {
      if (EXT.equals (sSystemID) && m_sExtDtd != null)
        return new InputSource (new NonBlockingStringReader (m_sExtDtd));
      return new InputSource (new NonBlockingStringReader (""));
    }
  }

  private static final VcCase [] CASES = { new VcCase ("Root Element Type",
                                                       null,
                                                       "<!DOCTYPE a [<!ELEMENT a EMPTY><!ELEMENT b EMPTY>]><b/>",
                                                       1,
                                                       "(Root Element Type)",
                                                       null,
                                                       "<!DOCTYPE a [<!ELEMENT a EMPTY><!ELEMENT b EMPTY>]><a/>"),
                                            new VcCase ("Proper Declaration/PE Nesting",
                                                        "<!ENTITY % e 'EMPTY>'><!ELEMENT a %e;",
                                                        "<!DOCTYPE a SYSTEM 'ext.dtd'><a/>",
                                                        1,
                                                        "(Proper Declaration/PE Nesting)",
                                                        "<!ENTITY % e 'EMPTY'><!ELEMENT a %e;>",
                                                        "<!DOCTYPE a SYSTEM 'ext.dtd'><a/>"),
                                            new VcCase ("Standalone Document Declaration (default attribute)",
                                                        "<!ELEMENT a EMPTY><!ATTLIST a x CDATA 'd'>",
                                                        SA + "<!DOCTYPE a SYSTEM 'ext.dtd'><a/>",
                                                        1,
                                                        "gets its default value from external markup in a standalone document",
                                                        "<!ELEMENT a EMPTY><!ATTLIST a x CDATA 'd'>",
                                                        SA + "<!DOCTYPE a SYSTEM 'ext.dtd'><a x='d'/>"),
                                            new VcCase ("Standalone Document Declaration (attribute normalisation)",
                                                        "<!ELEMENT a EMPTY><!ATTLIST a x NMTOKENS #IMPLIED>",
                                                        SA + "<!DOCTYPE a SYSTEM 'ext.dtd'><a x=' p  q '/>",
                                                        1,
                                                        "is changed by normalisation",
                                                        "<!ELEMENT a EMPTY><!ATTLIST a x NMTOKENS #IMPLIED>",
                                                        SA + "<!DOCTYPE a SYSTEM 'ext.dtd'><a x='p q'/>"),
                                            new VcCase ("Standalone Document Declaration (white space in element content)",
                                                        "<!ELEMENT a (b)><!ELEMENT b EMPTY>",
                                                        SA + "<!DOCTYPE a SYSTEM 'ext.dtd'><a> <b/></a>",
                                                        1,
                                                        "White space occurs in the element content of 'a'",
                                                        "<!ELEMENT a (b)><!ELEMENT b EMPTY>",
                                                        SA + "<!DOCTYPE a SYSTEM 'ext.dtd'><a><b/></a>"),
                                            new VcCase ("Element Valid (undeclared element type)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY>]><a><b/></a>",
                                                        1,
                                                        "Element type 'b' must be declared (Element Valid)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY><!ELEMENT b EMPTY>]><a><b/>text</a>"),
                                            new VcCase ("Element Valid (wrong order)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (b,c)><!ELEMENT b EMPTY><!ELEMENT c EMPTY>]><a><c/><b/></a>",
                                                        1,
                                                        "'c' is not allowed here in the content of 'a'",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (b,c)><!ELEMENT b EMPTY><!ELEMENT c EMPTY>]><a><b/><c/></a>"),
                                            new VcCase ("Element Valid (incomplete content)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (b,c)><!ELEMENT b EMPTY><!ELEMENT c EMPTY>]><a><b/></a>",
                                                        1,
                                                        "The content of element 'a' is incomplete",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (b,c?)><!ELEMENT b EMPTY><!ELEMENT c EMPTY>]><a><b/></a>"),
                                            new VcCase ("Element Valid (character data in element content)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (b,c)><!ELEMENT b EMPTY><!ELEMENT c EMPTY>]><a><b/>x<c/></a>",
                                                        1,
                                                        "Character data is not allowed in the element content of 'a'",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (b,c)><!ELEMENT b EMPTY><!ELEMENT c EMPTY>]><a>\n  <b/>\t<c/>\r\n</a>"),
                                            new VcCase ("Element Valid (white space in a CDATA section in element content)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (b,c)><!ELEMENT b EMPTY><!ELEMENT c EMPTY>]><a><b/><![CDATA[ ]]><c/></a>",
                                                        1,
                                                        "Character data is not allowed in the element content of 'a'",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (b,c)><!ELEMENT b EMPTY><!ELEMENT c EMPTY><!ENTITY ws ' '>]><a><b/>&ws;<c/></a>"),
                                            new VcCase ("Element Valid (white space character reference in element content)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (b,c)><!ELEMENT b EMPTY><!ELEMENT c EMPTY>]><a><b/>&#32;<c/></a>",
                                                        1,
                                                        "Character data is not allowed in the element content of 'a'",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (b,c)><!ELEMENT b EMPTY><!ELEMENT c EMPTY>]><a><b/><!--c--><?pi?><c/></a>"),
                                            new VcCase ("Element Valid (EMPTY with white space)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY>]><a> </a>",
                                                        1,
                                                        "The element 'a' is declared EMPTY but has content",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY>]><a></a>"),
                                            new VcCase ("Element Valid (EMPTY with a comment)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY>]><a><!--c--></a>",
                                                        1,
                                                        "declared EMPTY but contains a comment",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY>]><a/>"),
                                            new VcCase ("Element Valid (EMPTY with a processing instruction)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY>]><a><?pi data?></a>",
                                                        1,
                                                        "declared EMPTY but contains a processing instruction",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY>]><a/><?pi data?>"),
                                            new VcCase ("Element Valid (EMPTY with an empty entity reference)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ENTITY e ''>]><a>&e;</a>",
                                                        1,
                                                        "declared EMPTY but contains a reference to entity 'e'",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ENTITY e ''>]><a/>"),
                                            new VcCase ("Element Valid (EMPTY with an element)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ELEMENT b EMPTY>]><a><b/></a>",
                                                        1,
                                                        "is declared EMPTY but contains the element 'b'",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY><!ELEMENT b EMPTY>]><a><b/></a>"),
                                            new VcCase ("Element Valid (mixed content)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (#PCDATA|b)*><!ELEMENT b EMPTY><!ELEMENT c EMPTY>]><a>x<c/>y</a>",
                                                        1,
                                                        "The element 'c' is not allowed in the mixed content of 'a'",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (#PCDATA|b)*><!ELEMENT b EMPTY><!ELEMENT c EMPTY>]><a>x<b/>y<b/><![CDATA[z]]></a>"),
                                            new VcCase ("Element Valid (#PCDATA only)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (#PCDATA)><!ELEMENT b EMPTY>]><a><b/></a>",
                                                        1,
                                                        "The element 'b' is not allowed in the mixed content of 'a'",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (#PCDATA)><!ELEMENT b EMPTY>]><a>text&#32;<!--c--></a>"),
                                            new VcCase ("Attribute Value Type",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY>]><a x='1'/>",
                                                        1,
                                                        "Attribute 'x' must be declared for element type 'a'",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a x CDATA #IMPLIED>]><a x='1'/>"),
                                            new VcCase ("Unique Element Type Declaration",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ELEMENT a ANY>]><a/>",
                                                        1,
                                                        "(Unique Element Type Declaration)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY>]><a/>"),
                                            new VcCase ("Proper Group/PE Nesting (children)",
                                                        "<!ENTITY % g '(b'><!ELEMENT a %g;)><!ELEMENT b EMPTY>",
                                                        "<!DOCTYPE a SYSTEM 'ext.dtd'><a><b/></a>",
                                                        1,
                                                        "(Proper Group/PE Nesting)",
                                                        "<!ENTITY % g '(b)'><!ELEMENT a %g;><!ELEMENT b EMPTY>",
                                                        "<!DOCTYPE a SYSTEM 'ext.dtd'><a><b/></a>"),
                                            new VcCase ("Proper Group/PE Nesting (mixed)",
                                                        "<!ENTITY % m '(#PCDATA'><!ELEMENT a %m;)>",
                                                        "<!DOCTYPE a SYSTEM 'ext.dtd'><a/>",
                                                        1,
                                                        "(Proper Group/PE Nesting)",
                                                        "<!ENTITY % m '(#PCDATA)'><!ELEMENT a %m;>",
                                                        "<!DOCTYPE a SYSTEM 'ext.dtd'><a/>"),
                                            new VcCase ("No Duplicate Types",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (#PCDATA|b|b)*><!ELEMENT b EMPTY>]><a/>",
                                                        1,
                                                        "The element type 'b' occurs more than once in the mixed content model of 'a'",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a (#PCDATA|b)*><!ELEMENT b EMPTY>]><a/>"),
                                            new VcCase ("ID (unique)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r (a,a)><!ELEMENT a EMPTY><!ATTLIST a i ID #IMPLIED>]><r><a i='x'/><a i='x'/></r>",
                                                        1,
                                                        "The ID value 'x' is not unique (ID)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r (a,a)><!ELEMENT a EMPTY><!ATTLIST a i ID #IMPLIED>]><r><a i='x'/><a i='y'/></r>"),
                                            new VcCase ("ID (Name)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a i ID #IMPLIED>]><a i='1x'/>",
                                                        1,
                                                        "must be a valid name (ID)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a i ID #IMPLIED>]><a i=' x1 '/>"),
                                            new VcCase ("One ID per Element Type",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a i ID #IMPLIED j ID #IMPLIED>]><a/>",
                                                        1,
                                                        "(One ID per Element Type)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a i ID #IMPLIED j IDREF #IMPLIED>]><a/>"),
                                            new VcCase ("ID Attribute Default",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a i ID 'x'>]><a/>",
                                                        1,
                                                        "(ID Attribute Default)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a i ID #REQUIRED>]><a i='x'/>"),
                                            new VcCase ("IDREF",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r (a*)><!ELEMENT a EMPTY><!ATTLIST a i ID #IMPLIED r IDREF #IMPLIED>]><r><a i='x' r='y'/></r>",
                                                        1,
                                                        "The IDREF 'y' does not match the value of any ID attribute (IDREF)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r (a*)><!ELEMENT a EMPTY><!ATTLIST a i ID #IMPLIED r IDREF #IMPLIED>]><r><a r='x'/><a i='x' r='x'/></r>"),
                                            new VcCase ("IDREF (Name)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r (a*)><!ELEMENT a EMPTY><!ATTLIST a i ID #IMPLIED r IDREF #IMPLIED>]><r><a r='1'/></r>",
                                                        1,
                                                        "must be a valid name (IDREF)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r (a*)><!ELEMENT a EMPTY><!ATTLIST a i ID #IMPLIED r IDREF #IMPLIED>]><r><a i='_1' r='_1'/></r>"),
                                            new VcCase ("IDREFS",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r (a*)><!ELEMENT a EMPTY><!ATTLIST a i ID #IMPLIED r IDREFS #IMPLIED>]><r><a i='x' r='x y'/></r>",
                                                        1,
                                                        "The IDREF 'y' does not match the value of any ID attribute (IDREF)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r (a*)><!ELEMENT a EMPTY><!ATTLIST a i ID #IMPLIED r IDREFS #IMPLIED>]><r><a i='x' r=' x  y '/><a i='y'/></r>"),
                                            new VcCase ("IDREFS (empty)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r EMPTY><!ATTLIST r r IDREFS #IMPLIED>]><r r=''/>",
                                                        1,
                                                        "must be a list of names (IDREFS)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r EMPTY><!ATTLIST r i ID #IMPLIED r IDREFS #IMPLIED>]><r i='x' r='x'/>"),
                                            new VcCase ("NMTOKENS (empty)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r EMPTY><!ATTLIST r t NMTOKENS #IMPLIED>]><r t=''/>",
                                                        1,
                                                        "must be a list of name tokens (Name Token)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r EMPTY><!ATTLIST r t NMTOKENS #IMPLIED>]><r t='1 2'/>"),
                                            new VcCase ("ENTITIES (empty)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r EMPTY><!ATTLIST r e ENTITIES #IMPLIED><!NOTATION n SYSTEM 'n'><!ENTITY u SYSTEM 'u.bin' NDATA n>]><r e=''/>",
                                                        1,
                                                        "must name an unparsed entity (Entity Name)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r EMPTY><!ATTLIST r e ENTITIES #IMPLIED><!NOTATION n SYSTEM 'n'><!ENTITY u SYSTEM 'u.bin' NDATA n>]><r e='u'/>"),
                                            new VcCase ("Entity Name (parsed entity)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a e ENTITY #IMPLIED><!NOTATION n SYSTEM 'n'><!ENTITY p 'parsed'><!ENTITY u SYSTEM 'u.bin' NDATA n>]><a e='p'/>",
                                                        1,
                                                        "must name an unparsed entity declared in the DTD (Entity Name)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a e ENTITY #IMPLIED><!NOTATION n SYSTEM 'n'><!ENTITY p 'parsed'><!ENTITY u SYSTEM 'u.bin' NDATA n>]><a e='u'/>"),
                                            new VcCase ("Entity Name (ENTITIES)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a e ENTITIES #IMPLIED><!NOTATION n SYSTEM 'n'><!ENTITY u SYSTEM 'u.bin' NDATA n>]><a e='u x'/>",
                                                        1,
                                                        "(Entity Name)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a e ENTITIES #IMPLIED><!NOTATION n SYSTEM 'n'><!ENTITY u SYSTEM 'u.bin' NDATA n>]><a e='u u'/>"),
                                            new VcCase ("Entity Name (defaulted)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a e ENTITY 'nope'>]><a/>",
                                                        1,
                                                        "(Entity Name)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a e ENTITY 'u'><!NOTATION n SYSTEM 'n'><!ENTITY u SYSTEM 'u.bin' NDATA n>]><a/>"),
                                            new VcCase ("Name Token (NMTOKEN)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a t NMTOKEN #IMPLIED>]><a t='a b'/>",
                                                        1,
                                                        "must be a valid name token (Name Token)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a t NMTOKEN #IMPLIED>]><a t=' -x.1 '/>"),
                                            new VcCase ("Name Token (NMTOKENS)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a t NMTOKENS #IMPLIED>]><a t='a $'/>",
                                                        1,
                                                        "must be a list of name tokens (Name Token)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a t NMTOKENS #IMPLIED>]><a t=' a  1 '/>"),
                                            new VcCase ("Notation Attributes",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY><!NOTATION n1 SYSTEM 'a'><!NOTATION n2 SYSTEM 'b'><!ATTLIST a n NOTATION (n1) #IMPLIED>]><a n='n2'/>",
                                                        1,
                                                        "must be one of the declared values (Notation Attributes)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY><!NOTATION n1 SYSTEM 'a'><!NOTATION n2 SYSTEM 'b'><!ATTLIST a n NOTATION (n1) #IMPLIED>]><a n='n1'/>"),
                                            new VcCase ("One Notation Per Element Type",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY><!NOTATION n1 SYSTEM 'a'><!ATTLIST a n NOTATION (n1) #IMPLIED m NOTATION (n1) #IMPLIED>]><a/>",
                                                        1,
                                                        "(One Notation Per Element Type)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY><!NOTATION n1 SYSTEM 'a'><!ATTLIST a n NOTATION (n1) #IMPLIED m CDATA #IMPLIED>]><a/>"),
                                            new VcCase ("No Notation on Empty Element",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!NOTATION n1 SYSTEM 'a'><!ATTLIST a n NOTATION (n1) #IMPLIED>]><a/>",
                                                        1,
                                                        "must not be declared for the EMPTY element type 'a'",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY><!NOTATION n1 SYSTEM 'a'><!ATTLIST a n NOTATION (n1) #IMPLIED>]><a/>"),
                                            new VcCase ("No Duplicate Tokens (enumeration)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a x (p|q|p) #IMPLIED>]><a/>",
                                                        1,
                                                        "The value 'p' occurs more than once in the enumeration of attribute 'x' (No Duplicate Tokens)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a x (p|q) #IMPLIED>]><a/>"),
                                            new VcCase ("No Duplicate Tokens (notation)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY><!NOTATION n1 SYSTEM 'a'><!ATTLIST a n NOTATION (n1|n1) #IMPLIED>]><a/>",
                                                        1,
                                                        "(No Duplicate Tokens)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY><!NOTATION n1 SYSTEM 'a'><!ATTLIST a n NOTATION (n1) #IMPLIED>]><a/>"),
                                            new VcCase ("Enumeration",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a x (p|q) #IMPLIED>]><a x='r'/>",
                                                        1,
                                                        "must be one of the declared values (Enumeration)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a x (p|q) #IMPLIED>]><a x=' q '/>"),
                                            new VcCase ("Required Attribute",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a x CDATA #REQUIRED>]><a/>",
                                                        1,
                                                        "Attribute 'x' is required for element type 'a' (Required Attribute)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a x CDATA #REQUIRED>]><a x=''/>"),
                                            new VcCase ("Attribute Default Value Syntactically Correct (name token)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a x NMTOKEN '$'>]><a x='y'/>",
                                                        1,
                                                        "(Attribute Default Value Syntactically Correct)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a x NMTOKEN 'y'>]><a/>"),
                                            new VcCase ("Attribute Default Value Syntactically Correct (enumeration)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a x (p|q) 'r'>]><a x='p'/>",
                                                        1,
                                                        "is not one of the enumerated values (Attribute Default Value Syntactically Correct)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a x (p|q) 'q'>]><a/>"),
                                            new VcCase ("Attribute Default Value Syntactically Correct (IDREFS)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r EMPTY><!ATTLIST r i ID #IMPLIED x IDREFS 'a 1'>]><r i='a' x='a'/>",
                                                        1,
                                                        "is not a list of names (Attribute Default Value Syntactically Correct)",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r EMPTY><!ATTLIST r i ID #IMPLIED x IDREFS 'a  a'>]><r i='a'/>"),
                                            new VcCase ("Fixed Attribute Default",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a x CDATA #FIXED 'f'>]><a x='g'/>",
                                                        1,
                                                        "must have the fixed value 'f'",
                                                        null,
                                                        "<!DOCTYPE r [<!ELEMENT r (a,a)><!ELEMENT a EMPTY><!ATTLIST a x CDATA #FIXED 'f'>]><r><a x='f'/><a/></r>"),
                                            new VcCase ("Notation Declared (attribute)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY><!ATTLIST a n NOTATION (nn) #IMPLIED>]><a/>",
                                                        1,
                                                        "The notation 'nn' used in attribute 'n' is not declared",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY><!ATTLIST a n NOTATION (nn) #IMPLIED><!NOTATION nn SYSTEM 'x'>]><a/>"),
                                            new VcCase ("Notation Declared (unparsed entity)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY><!ENTITY u SYSTEM 'u.bin' NDATA nn>]><a/>",
                                                        1,
                                                        "The notation 'nn' of the unparsed entity 'u' is not declared",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a ANY><!ENTITY u SYSTEM 'u.bin' NDATA nn><!NOTATION nn PUBLIC '-//N//EN'>]><a/>"),
                                            new VcCase ("Unique Notation Name",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!NOTATION n SYSTEM 'a'><!NOTATION n SYSTEM 'b'>]><a/>",
                                                        1,
                                                        "(Unique Notation Name)",
                                                        null,
                                                        "<!DOCTYPE a [<!ELEMENT a EMPTY><!NOTATION n SYSTEM 'a'><!NOTATION m SYSTEM 'a'>]><a/>"),
                                            new VcCase ("Entity Declared (content)",
                                                        "<!ELEMENT a (#PCDATA)>",
                                                        "<!DOCTYPE a SYSTEM 'ext.dtd'><a>&u;</a>",
                                                        1,
                                                        "The entity 'u' was referenced, but not declared",
                                                        "<!ELEMENT a (#PCDATA)><!ENTITY u 'x'>",
                                                        "<!DOCTYPE a SYSTEM 'ext.dtd'><a>&u;</a>"),
                                            new VcCase ("Entity Declared (attribute value)",
                                                        "<!ELEMENT a EMPTY><!ATTLIST a x CDATA #IMPLIED>",
                                                        "<!DOCTYPE a SYSTEM 'ext.dtd'><a x='&u;'/>",
                                                        1,
                                                        "The entity 'u' was referenced, but not declared",
                                                        "<!ELEMENT a EMPTY><!ATTLIST a x CDATA #IMPLIED><!ENTITY u 'x'>",
                                                        "<!DOCTYPE a SYSTEM 'ext.dtd'><a x='&u;'/>"),
                                            new VcCase ("Entity Declared (parameter entity)",
                                                        "<!ELEMENT a EMPTY>",
                                                        "<!DOCTYPE a SYSTEM 'ext.dtd' [%u;]><a/>",
                                                        1,
                                                        "The parameter entity '%u;' was referenced, but not declared",
                                                        "<!ELEMENT a EMPTY>",
                                                        "<!DOCTYPE a SYSTEM 'ext.dtd' [<!ENTITY % u ''>%u;]><a/>"),
                                            new VcCase ("Entity Declared (internal subset with parameter entity reference)",
                                                        null,
                                                        "<!DOCTYPE a [<!ENTITY % p '<!ELEMENT a ANY>'>%p;]><a>&u;</a>",
                                                        1,
                                                        "The entity 'u' was referenced, but not declared",
                                                        null,
                                                        "<!DOCTYPE a [<!ENTITY % p '<!ELEMENT a ANY>'>%p;<!ENTITY u 'x'>]><a>&u;</a>") };

  @NonNull
  private static ErrorCollector _parse (@NonNull final EParserFlavour eFlavour,
                                        final boolean bValidating,
                                        @Nullable final String sExtDtd,
                                        @NonNull final String sXml) throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader (eFlavour);
    aReader.setFeature ("http://xml.org/sax/features/validation", bValidating);
    final ErrorCollector aCollector = new ErrorCollector (sExtDtd);
    aReader.setErrorHandler (aCollector);
    aReader.setEntityResolver (aCollector);
    aReader.setContentHandler (aCollector);
    aReader.parse (new InputSource (new NonBlockingStringReader (sXml)));
    return aCollector;
  }

  @Test
  public void testInvalidDocuments () throws Exception
  {
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
      for (final VcCase aCase : CASES)
      {
        final ErrorCollector aResult = _parse (eFlavour, true, aCase.m_sInvalidDtd, aCase.m_sInvalidDoc);
        final String sMsg = eFlavour + " " + aCase.m_sName + ": " + aResult.m_aErrors;
        assertEquals (sMsg, aCase.m_nErrors, aResult.m_aErrors.size ());
        assertTrue (sMsg, aResult.m_aErrors.get (0).contains (aCase.m_sMessage));
      }
  }

  @Test
  public void testValidDocuments () throws Exception
  {
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
      for (final VcCase aCase : CASES)
      {
        final ErrorCollector aResult = _parse (eFlavour, true, aCase.m_sValidDtd, aCase.m_sValidDoc);
        assertEquals (eFlavour + " " + aCase.m_sName + ": " + aResult.m_aErrors, 0, aResult.m_aErrors.size ());
      }
  }

  @Test
  public void testNoErrorsWhenNotValidating () throws Exception
  {
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
      for (final VcCase aCase : CASES)
      {
        final ErrorCollector aResult = _parse (eFlavour, false, aCase.m_sInvalidDtd, aCase.m_sInvalidDoc);
        assertEquals (eFlavour + " " + aCase.m_sName + ": " + aResult.m_aErrors, 0, aResult.m_aErrors.size ());
      }
  }

  @Test
  public void testStandaloneNoIsValid () throws Exception
  {
    // the standalone cases are valid with standalone='no'
    for (final VcCase aCase : CASES)
      if (aCase.m_sInvalidDoc.startsWith (SA))
      {
        final String sDoc = "<?xml version='1.0' standalone='no'?>" + aCase.m_sInvalidDoc.substring (SA.length ());
        final ErrorCollector aResult = _parse (EParserFlavour.FAST, true, aCase.m_sInvalidDtd, sDoc);
        assertEquals (aCase.m_sName + ": " + aResult.m_aErrors, 0, aResult.m_aErrors.size ());
      }
  }

  @Test
  public void testStandaloneEntityReferenceIsFatal () throws Exception
  {
    // The fourth case of Standalone Document Declaration (a reference to an entity declared in
    // external markup) is covered by WFC Entity Declared, which applies to standalone='yes': a
    // fatal error, validating or not
    for (final boolean bValidating : new boolean [] { true, false })
    {
      try
      {
        _parse (EParserFlavour.FAST, bValidating, "<!ELEMENT a (#PCDATA)><!ENTITY e 'x'>", SA + "<!DOCTYPE a SYSTEM 'ext.dtd'><a>&e;</a>");
        fail ();
      }
      catch (final SAXParseException ex)
      {
        assertTrue (ex.getMessage (), ex.getMessage ().contains ("The entity 'e' was referenced, but not declared"));
      }
      // declared in the internal subset: fine
      final ErrorCollector aResult = _parse (EParserFlavour.FAST,
                                             bValidating,
                                             "<!ELEMENT a (#PCDATA)>",
                                             SA + "<!DOCTYPE a SYSTEM 'ext.dtd' [<!ENTITY e 'x'>]><a>&e;</a>");
      assertEquals (aResult.m_aErrors.toString (), 0, aResult.m_aErrors.size ());
    }
  }

  @Test
  public void testNoGrammar () throws Exception
  {
    final ErrorCollector aResult = _parse (EParserFlavour.FAST, true, null, "<a/>");
    assertEquals (aResult.m_aErrors.toString (), 1, aResult.m_aErrors.size ());
    assertTrue (aResult.m_aErrors.get (0), aResult.m_aErrors.get (0).contains ("no grammar found"));
    assertEquals (0, _parse (EParserFlavour.FAST, false, null, "<a/>").m_aErrors.size ());
  }

  @Test
  public void testIgnorableWhitespace () throws Exception
  {
    // white space in element content is reported as ignorable, validating or not
    for (final boolean bValidating : new boolean [] { true, false })
    {
      final ErrorCollector aResult = _parse (EParserFlavour.FAST,
                                             bValidating,
                                             null,
                                             "<!DOCTYPE a [<!ELEMENT a (b,c)><!ELEMENT b EMPTY><!ELEMENT c (#PCDATA)>]><a>\n  <b/>\t<c> </c>\n</a>");
      assertEquals ("\n  \t\n", aResult.m_aIgnorable.toString ());
      assertEquals (0, aResult.m_aErrors.size ());
    }
  }

  @Test
  public void testUndeclaredEntityIsSkipped () throws Exception
  {
    for (final boolean bValidating : new boolean [] { true, false })
    {
      final ErrorCollector aResult = _parse (EParserFlavour.FAST, bValidating, "<!ELEMENT a (#PCDATA)>", "<!DOCTYPE a SYSTEM 'ext.dtd'><a>&u;</a>");
      assertEquals ("[u]", aResult.m_aSkipped.toString ());
      assertEquals (bValidating ? 1 : 0, aResult.m_aErrors.size ());
    }
  }

  @Test
  public void testDuplicateAttributeAndEntityDeclarationsAreWarnings () throws Exception
  {
    for (final boolean bValidating : new boolean [] { true, false })
    {
      final ErrorCollector aResult = _parse (EParserFlavour.FAST,
                                             bValidating,
                                             null,
                                             "<!DOCTYPE a [<!ELEMENT a EMPTY><!ATTLIST a x CDATA #IMPLIED x CDATA #IMPLIED><!ENTITY e 'a'><!ENTITY e 'b'>]><a/>");
      assertEquals (0, aResult.m_aErrors.size ());
      assertEquals (aResult.m_aWarnings.toString (), 2, aResult.m_aWarnings.size ());
    }
  }

  @Test
  public void testFirstElementDeclarationIsUsed () throws Exception
  {
    // with a duplicate declaration, the first one is used for validation
    final ErrorCollector aResult = _parse (EParserFlavour.FAST, true, null, "<!DOCTYPE a [<!ELEMENT a EMPTY><!ELEMENT a ANY>]><a>x</a>");
    assertEquals (aResult.m_aErrors.toString (), 2, aResult.m_aErrors.size ());
    assertTrue (aResult.m_aErrors.get (1), aResult.m_aErrors.get (1).contains ("declared EMPTY but has content"));
  }

  @Test
  public void testErrorLocation () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setFeature ("http://xml.org/sax/features/validation", true);
    final List <SAXParseException> aErrors = new ArrayList <> ();
    aReader.setErrorHandler (new DefaultHandler2 ()
    {
      @Override
      public void error (final SAXParseException ex)
      {
        aErrors.add (ex);
      }
    });
    aReader.parse (new InputSource (new NonBlockingStringReader ("<!DOCTYPE a [\n<!ELEMENT a (b)>\n<!ELEMENT b EMPTY>\n]>\n<a>\n<c/>\n</a>")));
    // c is undeclared and not allowed in a
    assertEquals (2, aErrors.size ());
    for (final SAXParseException ex : aErrors)
      assertEquals (ex.getMessage (), 6, ex.getLineNumber ());
  }
}
