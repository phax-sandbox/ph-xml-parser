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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of the events of {@link org.xml.sax.ext.DeclHandler}, {@link org.xml.sax.DTDHandler} and
 * the DTD related events of {@link org.xml.sax.ext.LexicalHandler}.
 *
 * @author Philip Helger
 */
public final class DeclHandlerTest
{
  private static final String DOC_URI = "http://example.org/doc.xml";

  /** Records all DTD related events */
  private static final class Recorder extends DefaultHandler2
  {
    private final List <String> m_aEvents = new ArrayList <> ();
    private final List <String> m_aWarnings = new ArrayList <> ();

    @Override
    public void elementDecl (final String sName, final String sModel)
    {
      m_aEvents.add ("element " + sName + " " + sModel);
    }

    @Override
    public void attributeDecl (final String sElementName, final String sAttrName, final String sType, final String sMode, final String sValue)
    {
      m_aEvents.add ("attribute " + sElementName + " " + sAttrName + " " + sType + " " + sMode + " " + sValue);
    }

    @Override
    public void internalEntityDecl (final String sName, final String sValue)
    {
      m_aEvents.add ("internal " + sName + " " + sValue);
    }

    @Override
    public void externalEntityDecl (final String sName, final String sPublicID, final String sSystemID)
    {
      m_aEvents.add ("external " + sName + " " + sPublicID + " " + sSystemID);
    }

    @Override
    public void notationDecl (final String sName, final String sPublicID, final String sSystemID)
    {
      m_aEvents.add ("notation " + sName + " " + sPublicID + " " + sSystemID);
    }

    @Override
    public void unparsedEntityDecl (final String sName, final String sPublicID, final String sSystemID, final String sNotationName)
    {
      m_aEvents.add ("unparsed " + sName + " " + sPublicID + " " + sSystemID + " " + sNotationName);
    }

    @Override
    public void startDTD (final String sName, final String sPublicID, final String sSystemID)
    {
      m_aEvents.add ("startDTD " + sName + " " + sPublicID + " " + sSystemID);
    }

    @Override
    public void endDTD ()
    {
      m_aEvents.add ("endDTD");
    }

    @Override
    public void startEntity (final String sName)
    {
      m_aEvents.add ("[" + sName);
    }

    @Override
    public void endEntity (final String sName)
    {
      m_aEvents.add (sName + "]");
    }

    @Override
    public void comment (final char [] aCh, final int nStart, final int nLength)
    {
      m_aEvents.add ("comment " + new String (aCh, nStart, nLength));
    }

    @Override
    public void processingInstruction (final String sTarget, final String sData)
    {
      m_aEvents.add ("pi " + sTarget + " " + sData);
    }

    @Override
    public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
    {
      m_aEvents.add ("<" + sQName);
    }

    @Override
    public void warning (final SAXParseException ex)
    {
      m_aWarnings.add (ex.getMessage ());
    }

    @Override
    public InputSource resolveEntity (final String sName, final String sPublicID, final String sBaseURI, final String sSystemID)
    {
      if ("ext.dtd".equals (sSystemID))
        return new InputSource (new NonBlockingStringReader ("<!ELEMENT b EMPTY><!ENTITY % q '<!ATTLIST b y CDATA \"1\">'>%q;"));
      return new InputSource (new NonBlockingStringReader (""));
    }
  }

  private static final String INTERNAL_SUBSET = "<!ELEMENT a (b, (c|d)*, e?)+>" +
                                                "<!ELEMENT c ANY>" +
                                                "<!ELEMENT d ( #PCDATA ) >" +
                                                "<!ELEMENT e (#PCDATA | b | c)*>" +
                                                "<!ELEMENT c EMPTY>" +
                                                "<!--dtd comment-->" +
                                                "<?dtdpi some data?>" +
                                                "<!ATTLIST a x CDATA 'v' y ID #IMPLIED z (p|q) #REQUIRED n NOTATION (gif|png) #IMPLIED f CDATA #FIXED 'fix'>" +
                                                "<!ATTLIST a x CDATA 'other' t NMTOKENS 's t'>" +
                                                "<!ENTITY i 'internal &#60; text'>" +
                                                "<!ENTITY i 'duplicate'>" +
                                                "<!ENTITY % pi 'pe text'>" +
                                                "<!ENTITY ext SYSTEM 'ext.xml'>" +
                                                "<!ENTITY pub PUBLIC '-//P//EN' 'sub/pub.xml'>" +
                                                "<!ENTITY % pext SYSTEM 'pext.ent'>" +
                                                "<!NOTATION gif PUBLIC '-//GIF//EN'>" +
                                                "<!NOTATION png SYSTEM 'viewer/png'>" +
                                                "<!NOTATION gif SYSTEM 'duplicate'>" +
                                                "<!ENTITY pic SYSTEM 'pic.gif' NDATA gif>";

  @NonNull
  private static Recorder _parse (@NonNull final String sXml, final boolean bResolveDtdURIs, final boolean bLexical) throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final Recorder aRec = new Recorder ();
    aReader.setFeature ("http://xml.org/sax/features/resolve-dtd-uris", bResolveDtdURIs);
    aReader.setProperty ("http://xml.org/sax/properties/declaration-handler", aRec);
    if (bLexical)
      aReader.setProperty ("http://xml.org/sax/properties/lexical-handler", aRec);
    aReader.setDTDHandler (aRec);
    aReader.setContentHandler (aRec);
    aReader.setErrorHandler (aRec);
    aReader.setEntityResolver (aRec);
    final InputSource aSrc = new InputSource (new NonBlockingStringReader (sXml));
    aSrc.setSystemId (DOC_URI);
    aReader.parse (aSrc);
    return aRec;
  }

  @Test
  public void testDeclarations () throws Exception
  {
    final Recorder aRec = _parse ("<!DOCTYPE a [" + INTERNAL_SUBSET + "]><a z='p'/>", true, true);
    assertEquals ("[startDTD a null null, " +
                  "element a (b,(c|d)*,e?)+, " +
                  "element c ANY, " +
                  "element d (#PCDATA), " +
                  "element e (#PCDATA|b|c)*, " +
                  "comment dtd comment, " +
                  "pi dtdpi some data, " +
                  "attribute a x CDATA null v, " +
                  "attribute a y ID #IMPLIED null, " +
                  "attribute a z (p|q) #REQUIRED null, " +
                  "attribute a n NOTATION (gif|png) #IMPLIED null, " +
                  "attribute a f CDATA #FIXED fix, " +
                  "attribute a t NMTOKENS null s t, " +
                  "internal i internal < text, " +
                  "internal %pi pe text, " +
                  "external ext null http://example.org/ext.xml, " +
                  "external pub -//P//EN http://example.org/sub/pub.xml, " +
                  "external %pext null http://example.org/pext.ent, " +
                  "notation gif -//GIF//EN null, " +
                  "notation png null http://example.org/viewer/png, " +
                  "unparsed pic null http://example.org/pic.gif gif, " +
                  "endDTD, " +
                  "<a]",
                  aRec.m_aEvents.toString ());
    // duplicate attribute and entity declarations are warnings
    assertEquals (aRec.m_aWarnings.toString (), 2, aRec.m_aWarnings.size ());
  }

  @Test
  public void testResolvedSystemIDsKeepTheCharacters () throws Exception
  {
    // XML 1.0 section 4.2.2: the escaping is for retrieving the resource, the reported system ID
    // keeps the characters as written (#10). The JDK parser differs: it reports a system ID that is
    // no URI reference (backslash, non-ASCII) relative and one with a space escaped
    final String sXml = "<!DOCTYPE a [<!NOTATION jpg SYSTEM 'viewer'>" +
                        "<!ENTITY pic SYSTEM 'images\\repository\\a.jpg' NDATA jpg>]><a/>";
    final Recorder aRec = _parse (sXml, true, false);
    final String sExpected = "unparsed pic null http://example.org/images\\repository\\a.jpg jpg";
    assertTrue (aRec.m_aEvents.toString (), aRec.m_aEvents.contains (sExpected));
  }

  @Test
  public void testSystemIDsAsWritten () throws Exception
  {
    final Recorder aRec = _parse ("<!DOCTYPE a [" + INTERNAL_SUBSET + "]><a z='p'/>", false, false);
    final List <String> aDecls = new ArrayList <> ();
    for (final String s : aRec.m_aEvents)
      if (s.startsWith ("external") || s.startsWith ("notation") || s.startsWith ("unparsed"))
        aDecls.add (s);
    assertEquals ("[external ext null ext.xml, " +
                  "external pub -//P//EN sub/pub.xml, " +
                  "external %pext null pext.ent, " +
                  "notation gif -//GIF//EN null, " +
                  "notation png null viewer/png, " +
                  "unparsed pic null pic.gif gif]",
                  aDecls.toString ());
    // without a lexical handler there are no comments and no DTD boundaries; PIs go to the
    // content handler
    assertFalse (aRec.m_aEvents.contains ("endDTD"));
    assertTrue (aRec.m_aEvents.contains ("pi dtdpi some data"));
  }

  @Test
  public void testExternalSubsetAndParameterEntities () throws Exception
  {
    final Recorder aRec = _parse ("<!DOCTYPE a PUBLIC '-//A//EN' 'ext.dtd' [<!ENTITY % p '<!ELEMENT a (b)>'>%p;]><a><b/></a>", true, true);
    assertEquals ("[startDTD a -//A//EN ext.dtd, " +
                  "internal %p <!ELEMENT a (b)>, " +
                  "[%p, " +
                  "element a (b), " +
                  "%p], " +
                  "[[dtd], " +
                  "element b EMPTY, " +
                  "internal %q <!ATTLIST b y CDATA \"1\">, " +
                  "[%q, " +
                  "attribute b y CDATA null 1, " +
                  "%q], " +
                  "[dtd]], " +
                  "endDTD, " +
                  "<a, " +
                  "<b]",
                  aRec.m_aEvents.toString ());
  }

  @Test
  public void testOnlyDTDHandler () throws Exception
  {
    // only a DTD handler: notations and unparsed entities are reported, before the root element
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final Recorder aRec = new Recorder ();
    aReader.setDTDHandler (aRec);
    assertEquals (aRec, aReader.getDTDHandler ());
    final InputSource aSrc = new InputSource (new NonBlockingStringReader ("<!DOCTYPE a [" + INTERNAL_SUBSET + "]><a z='p'/>"));
    aSrc.setSystemId (DOC_URI);
    aReader.parse (aSrc);
    assertEquals ("[notation gif -//GIF//EN null, notation png null http://example.org/viewer/png, unparsed pic null http://example.org/pic.gif gif]",
                  aRec.m_aEvents.toString ());
  }
}
