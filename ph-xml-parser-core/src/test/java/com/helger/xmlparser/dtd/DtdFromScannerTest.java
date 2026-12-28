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
package com.helger.xmlparser.dtd;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.parser.SymbolTable;
import com.helger.xmlparser.parser.XmlName;
import com.helger.xmlparser.parser.XmlParserSettings;
import com.helger.xmlparser.parser.XmlScanner;

/**
 * Tests of the DTD model as the scanner builds it from declarations: the first declaration of an
 * element type, attribute, entity or notation binds; models, defaults and the external flags.
 *
 * @author Philip Helger
 */
public final class DtdFromScannerTest
{
  private static final String INTERNAL_SUBSET = "<!ELEMENT r (a,(b|c)*)>" +
                                                "<!ELEMENT a EMPTY><!ELEMENT a ANY>" +
                                                "<!ATTLIST a x CDATA 'one' x CDATA 'two' i ID #IMPLIED>" +
                                                "<!ATTLIST a x NMTOKEN #REQUIRED y (p|q) 'p' t NMTOKENS '  p   q  ' c CDATA ' a&#10;b\tc '>" +
                                                "<!ENTITY e 'first'><!ENTITY e 'second'>" +
                                                "<!ENTITY % pe 'p1'><!ENTITY % pe 'p2'>" +
                                                "<!NOTATION n SYSTEM 'n1'><!NOTATION n SYSTEM 'n2'>" +
                                                "<!ENTITY u SYSTEM 'u.bin' NDATA n>" +
                                                "<!ELEMENT m (#PCDATA|a|b)*>" +
                                                "<!ATTLIST z k CDATA #IMPLIED>";

  @NonNull
  private static Dtd _parse (@NonNull final SymbolTable aSymbols,
                             @NonNull final XmlParserSettings aSettings,
                             @NonNull final String sXml) throws Exception
  {
    final XmlScanner aScanner = new XmlScanner (aSettings, aSymbols);
    aScanner.setInput (new InputSource (new NonBlockingStringReader (sXml)));
    while (aScanner.next () != XmlScanner.END_DOCUMENT)
    {
      // just scan
    }
    final Dtd ret = aScanner.getDtd ();
    assertNotNull (ret);
    return ret;
  }

  @NonNull
  private static List <String> _names (@NonNull final List <XmlName> aNames)
  {
    final List <String> ret = new ArrayList <> ();
    for (final XmlName a : aNames)
      ret.add (a.getQName ());
    return ret;
  }

  @Test
  public void testInternalSubset () throws Exception
  {
    final SymbolTable aSymbols = new SymbolTable (64, 1024);
    final XmlParserSettings aSettings = new XmlParserSettings ().setLoadExternalDtd (false).setKeepInternalSubset (true);
    final Dtd aDtd = _parse (aSymbols, aSettings, "<!DOCTYPE r PUBLIC '-//X//EN' 'r.dtd' [" + INTERNAL_SUBSET + "]><r><a/></r>");
    assertSame (aSymbols.lookup ("r"), aDtd.getName ());
    assertEquals ("-//X//EN", aDtd.getPublicID ());
    assertEquals ("r.dtd", aDtd.getSystemID ());
    assertEquals (INTERNAL_SUBSET, aDtd.getInternalSubset ());
    assertTrue (aDtd.hasExternalParts ());

    // element types in creation order (z only has an attribute-list declaration)
    assertEquals ("[r, a, m, z]", aDtd.getElements ().keySet ().toString ());

    final DtdElementDecl aR = aDtd.getElement (aSymbols.lookup ("r"));
    assertEquals (EDtdContentType.CHILDREN, aR.getContentType ());
    assertEquals ("(a,(b|c)*)", aR.getModelString ());
    assertFalse (aR.isExternal ());
    final ContentModelHelper aHelper = new ContentModelHelper (aSymbols);
    assertTrue (ContentModelHelper.matches (aR.getAutomaton (), aHelper.names (List.of ("a", "c", "b", "c"))));
    assertFalse (ContentModelHelper.matches (aR.getAutomaton (), aHelper.names (List.of ("b"))));

    // the first element type declaration binds
    final DtdElementDecl aA = aDtd.getElement (aSymbols.lookup ("a"));
    assertEquals (EDtdContentType.EMPTY, aA.getContentType ());
    assertEquals ("EMPTY", aA.getModelString ());

    // the first attribute declaration binds
    assertEquals (5, aA.getAttributeCount ());
    final DtdAttributeDecl aX = aA.getAttribute (aSymbols.lookup ("x"));
    assertEquals (EDtdAttributeType.CDATA, aX.getType ());
    assertEquals ("one", aX.getDefaultValue ());
    assertEquals (EDtdDefaultType.DEFAULT, aX.getDefaultType ());
    assertSame (aA.getAttribute (aSymbols.lookup ("i")), aA.getIDAttribute ());
    assertNull (aA.getNotationAttribute ());
    assertTrue (aA.needsAttributeProcessing ());
    final DtdAttributeDecl aY = aA.getAttribute (aSymbols.lookup ("y"));
    assertEquals (EDtdAttributeType.ENUMERATION, aY.getType ());
    assertEquals ("(p|q)", aY.getTypeString ());
    assertEquals ("p", aY.getDefaultValue ());
    // default values are normalised: tokenized types collapse spaces
    assertEquals ("p q", aA.getAttribute (aSymbols.lookup ("t")).getDefaultValue ());
    // CDATA: white space characters become spaces, a character reference is kept
    assertEquals (" a\nb c ", aA.getAttribute (aSymbols.lookup ("c")).getDefaultValue ());

    final DtdElementDecl aM = aDtd.getElement (aSymbols.lookup ("m"));
    assertEquals (EDtdContentType.MIXED, aM.getContentType ());
    assertEquals ("[a, b]", _names (aM.getMixedNames ()).toString ());
    assertEquals ("(#PCDATA|a|b)*", aM.getModelString ());
    assertNull (aM.getAutomaton ());

    final DtdElementDecl aZ = aDtd.getElement (aSymbols.lookup ("z"));
    assertFalse (aZ.isDeclared ());
    assertEquals (1, aZ.getAttributeCount ());

    // first entity declarations bind, general and parameter entities separately
    assertEquals ("first", aDtd.getGeneralEntity ("e").getValueAsString ());
    assertEquals ("p1", aDtd.getParameterEntity ("pe").getValueAsString ());
    assertNull (aDtd.getGeneralEntity ("pe"));
    final DtdEntityDecl aU = aDtd.getGeneralEntity ("u");
    assertTrue (aU.isUnparsed ());
    assertEquals ("n", aU.getNotation ());
    assertEquals ("u.bin", aU.getSystemID ());
    assertFalse (aU.isExternalDecl ());

    // first notation declaration binds
    assertEquals ("n1", aDtd.getNotation ("n").getSystemID ());
    assertEquals (1, aDtd.getNotations ().size ());
  }

  @Test
  public void testNoExternalParts () throws Exception
  {
    final Dtd aDtd = _parse (new SymbolTable (64, 1024), new XmlParserSettings (), "<!DOCTYPE r [<!ELEMENT r ANY>]><r/>");
    assertFalse (aDtd.hasExternalParts ());
    assertNull (aDtd.getPublicID ());
    assertNull (aDtd.getSystemID ());
    // not kept by default
    assertNull (aDtd.getInternalSubset ());

    // a parameter entity reference makes the DTD have external parts
    final Dtd aDtd2 = _parse (new SymbolTable (64, 1024),
                              new XmlParserSettings (),
                              "<!DOCTYPE r [<!ENTITY % p '<!ELEMENT r ANY>'>%p;]><r/>");
    assertTrue (aDtd2.hasExternalParts ());
    // declared in a parameter entity: external
    assertTrue (aDtd2.getElement (aDtd2.getName ()).isExternal ());
  }

  @Test
  public void testExternalSubset () throws Exception
  {
    final SymbolTable aSymbols = new SymbolTable (64, 1024);
    final XmlParserSettings aSettings = new XmlParserSettings ();
    aSettings.setEntityResolver ( (sPublicID, sSystemID) -> {
      if (sSystemID.endsWith ("ext.dtd"))
        return new InputSource (new NonBlockingStringReader ("<!ELEMENT r (#PCDATA)><!ATTLIST r x CDATA 'ext'><!ENTITY e 'ext'><!ENTITY f 'ext'>"));
      return null;
    });
    final Dtd aDtd = _parse (aSymbols,
                             aSettings,
                             "<!DOCTYPE r SYSTEM 'http://example.org/ext.dtd' [<!ATTLIST r x CDATA 'int'><!ENTITY e 'int'>]><r/>");
    final DtdElementDecl aR = aDtd.getElement (aSymbols.lookup ("r"));
    assertTrue (aR.isExternal ());
    assertEquals (EDtdContentType.MIXED, aR.getContentType ());
    // the internal subset is read first, so its declarations bind
    final DtdAttributeDecl aX = aR.getAttribute (aSymbols.lookup ("x"));
    assertEquals ("int", aX.getDefaultValue ());
    assertFalse (aX.isExternal ());
    assertEquals ("int", aDtd.getGeneralEntity ("e").getValueAsString ());
    assertFalse (aDtd.getGeneralEntity ("e").isExternalDecl ());
    assertEquals ("ext", aDtd.getGeneralEntity ("f").getValueAsString ());
    assertTrue (aDtd.getGeneralEntity ("f").isExternalDecl ());
    assertEquals ("http://example.org/ext.dtd", aDtd.getGeneralEntity ("f").getBaseURI ());
  }

  @Test
  public void testDoctypeText () throws Exception
  {
    // the text from "<!DOCTYPE" to ">" as written, also across buffer shifts (small buffer); the
    // internal subset is taken from it
    final String sDoctype = "<!DOCTYPE r PUBLIC '-//X//EN'\n  \"r.dtd\" [" + INTERNAL_SUBSET + "]  >";
    for (final int nBufSize : new int [] { 0, 16 })
    {
      final XmlParserSettings aSettings = new XmlParserSettings ().setLoadExternalDtd (false)
                                                                  .setKeepDoctypeText (true)
                                                                  .setKeepInternalSubset (true)
                                                                  .setCharBufferSize (nBufSize);
      final Dtd aDtd = _parse (new SymbolTable (64, 1024), aSettings, sDoctype + "<r><a/></r>");
      assertEquals (sDoctype, aDtd.getDoctypeText ());
      assertEquals (INTERNAL_SUBSET, aDtd.getInternalSubset ());
    }
    // only the text, no internal subset
    final XmlParserSettings aSettings = new XmlParserSettings ().setKeepDoctypeText (true);
    final Dtd aDtd = _parse (new SymbolTable (64, 1024), aSettings, "<!DOCTYPE r><r/>");
    assertEquals ("<!DOCTYPE r>", aDtd.getDoctypeText ());
    assertNull (aDtd.getInternalSubset ());
    // neither kept by default
    final Dtd aDtd2 = _parse (new SymbolTable (64, 1024), new XmlParserSettings (), "<!DOCTYPE r [<!ENTITY e 'v'>]><r/>");
    assertNull (aDtd2.getDoctypeText ());
    assertNull (aDtd2.getInternalSubset ());
  }

  @Test
  public void testProcessDtdOff () throws Exception
  {
    // the internal subset is read, but no declaration takes effect and no external part is read
    final XmlParserSettings aSettings = new XmlParserSettings ().setProcessDtd (false).setKeepDoctypeText (true);
    final SymbolTable aSymbols = new SymbolTable (64, 1024);
    final Dtd aDtd = _parse (aSymbols,
                             aSettings,
                             "<!DOCTYPE r SYSTEM 'does-not-exist.dtd' [<!ELEMENT r EMPTY><!ATTLIST r a CDATA 'd'>" +
                                        "<!ENTITY e 'v'><!NOTATION n SYSTEM 'n'><!ENTITY % p SYSTEM 'missing.ent'>%p;]><r/>");
    assertSame (aSymbols.lookup ("r"), aDtd.getName ());
    assertEquals ("does-not-exist.dtd", aDtd.getSystemID ());
    assertTrue (aDtd.getDoctypeText ().startsWith ("<!DOCTYPE r SYSTEM"));
    assertTrue (aDtd.getElements ().isEmpty ());
    assertTrue (aDtd.getGeneralEntities ().isEmpty ());
    assertTrue (aDtd.getNotations ().isEmpty ());
    assertFalse (aDtd.hasExternalParts ());

    // no attribute default from the ignored declaration
    final XmlScanner aScanner = new XmlScanner (aSettings, aSymbols);
    aScanner.setInput (new InputSource (new NonBlockingStringReader ("<!DOCTYPE r [<!ATTLIST r a CDATA 'd'>]><r/>")));
    assertEquals (XmlScanner.DOCTYPE, aScanner.next ());
    assertEquals (XmlScanner.START_ELEMENT, aScanner.next ());
    assertEquals (0, aScanner.getAttributeCount ());

    // a reference to an entity declared in the ignored DTD is undeclared: a fatal error
    final XmlScanner aScanner2 = new XmlScanner (aSettings, aSymbols);
    aScanner2.setInput (new InputSource (new NonBlockingStringReader ("<!DOCTYPE r [<!ENTITY e 'v'>]><r>&e;</r>")));
    try
    {
      while (aScanner2.next () != XmlScanner.END_DOCUMENT)
      {
        // just scan
      }
      fail ();
    }
    catch (final SAXParseException ex)
    {
      assertTrue (ex.getMessage (), ex.getMessage ().contains ("'e'"));
    }
  }
}
