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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.ext.Attributes2;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.base.string.StringReplace;
import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyAssume;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Property based test of the SAX {@link Attributes2} view of a start tag (<code>ScannerAttributes</code>).
 * Random start tags (with and without namespace processing, with attribute declarations of all
 * types and default kinds, defaulted namespace declarations) are parsed. The reference is an
 * attribute list computed by the test from XML 1.0 section 3.3 (declarations, defaults and
 * attribute-value normalisation), Namespaces in XML 1.0 and the SAX2 Javadoc of
 * <code>Attributes</code>/<code>Attributes2</code>: every index must give the expected qualified
 * name, URI, local name, value, type and specified/declared flags, the lookups by qualified name
 * and by (URI, local name) must return the index and the same values, and indexes or names that do
 * not identify an attribute must give <code>null</code>, -1 or the documented exceptions.
 *
 * @author Philip Helger
 */
public final class ScannerAttributesPropertyTest
{
  private static final String XMLNS_NS = XMLConstants.XMLNS_ATTRIBUTE_NS_URI;
  private static final String [] NAMES = { "x", "y", "a:x", "a:y", "b:x", "xmlns:a", "xmlns:b", "xmlns" };
  /** Attribute types as declared and as SAX reports them */
  private static final String [] [] TYPES = { { "CDATA", "CDATA" },
                                              { "ID", "ID" },
                                              { "IDREF", "IDREF" },
                                              { "IDREFS", "IDREFS" },
                                              { "ENTITY", "ENTITY" },
                                              { "ENTITIES", "ENTITIES" },
                                              { "NMTOKEN", "NMTOKEN" },
                                              { "NMTOKENS", "NMTOKENS" },
                                              { "(t1|t2)", "NMTOKEN" },
                                              { "NOTATION (n1|n2)", "NOTATION" } };
  private static final String [] VALUE_PIECES = { "t1", "t2", " ", "\t", "\n" };
  private static final String [] MODES = { "#IMPLIED", "#REQUIRED", "#FIXED", "" };

  /** One attribute definition of the ATTLIST of the element */
  private record AttDef (@NonNull String name, @NonNull String [] type, @NonNull String mode, @NonNull String rawDefault)
  {
    boolean isTokenized ()
    {
      return !type[0].equals ("CDATA");
    }

    boolean hasDefault ()
    {
      return mode.equals ("#FIXED") || mode.isEmpty ();
    }
  }

  /** One specified attribute */
  private record Attr (@NonNull String qName, @NonNull String rawValue)
  {}

  /** The expected properties of one reported attribute */
  private record Expected (@NonNull String uri,
                           @Nullable String localName,
                           @NonNull String value,
                           @NonNull String type,
                           boolean specified,
                           boolean declared)
  {}

  /** A random start tag with its DTD and the parser features */
  private static final class Sample
  {
    private final List <AttDef> m_aDefs = new ArrayList <> ();
    private final List <Attr> m_aSpecified = new ArrayList <> ();
    private boolean m_bNamespaces;
    private boolean m_bNamespacePrefixes;
    private boolean m_bXmlnsURIs;
    private boolean m_bValidating;
    private EParserFlavour m_eFlavour;

    @Nullable
    AttDef getDef (@NonNull final String sName)
    {
      for (final AttDef aDef : m_aDefs)
        if (aDef.name ().equals (sName))
          return aDef;
      return null;
    }

    @Nullable
    Attr getSpecified (@NonNull final String sName)
    {
      for (final Attr aAttr : m_aSpecified)
        if (aAttr.qName ().equals (sName))
          return aAttr;
      return null;
    }

    @NonNull
    String getDocument ()
    {
      final StringBuilder aSB = new StringBuilder ("<!DOCTYPE e [<!NOTATION n1 SYSTEM \"n1\"><!NOTATION n2 SYSTEM \"n2\">");
      if (!m_aDefs.isEmpty ())
      {
        aSB.append ("<!ATTLIST e");
        for (final AttDef aDef : m_aDefs)
        {
          aSB.append ("\n  ").append (aDef.name ()).append (' ').append (aDef.type ()[0]).append (' ').append (aDef.mode ());
          if (aDef.hasDefault ())
            aSB.append (" \"").append (aDef.rawDefault ()).append ('"');
        }
        aSB.append (">");
      }
      aSB.append ("]>\n<e");
      for (final Attr aAttr : m_aSpecified)
        aSB.append (' ').append (aAttr.qName ()).append ("=\"").append (aAttr.rawValue ()).append ('"');
      return aSB.append ("/>").toString ();
    }

    @Override
    public String toString ()
    {
      return getDocument () +
             " namespaces=" +
             m_bNamespaces +
             " namespace-prefixes=" +
             m_bNamespacePrefixes +
             " xmlns-uris=" +
             m_bXmlnsURIs +
             " validating=" +
             m_bValidating +
             " " +
             m_eFlavour;
    }
  }

  /** Random start tags with their DTD and random parser features */
  private static final IGenerator <Sample> SAMPLES = aChoices -> {
    final Sample ret = new Sample ();
    ret.m_bNamespaces = _draw (aChoices, 1) == 1;
    ret.m_bNamespacePrefixes = _draw (aChoices, 1) == 1;
    ret.m_bXmlnsURIs = _draw (aChoices, 1) == 1;
    ret.m_bValidating = _draw (aChoices, 1) == 1;
    ret.m_eFlavour = _draw (aChoices, 1) == 0 ? EParserFlavour.FAST : EParserFlavour.COMPACT;
    final int nDefs = _draw (aChoices, 5);
    for (int i = 0; i < nDefs; i++)
    {
      final String sName = NAMES[_draw (aChoices, NAMES.length - 1)];
      // namespace declarations are declared as CDATA only
      final String [] aType = _isNamespaceDecl (sName) ? TYPES[0] : TYPES[_draw (aChoices, TYPES.length - 1)];
      final String sMode = MODES[_draw (aChoices, MODES.length - 1)];
      final String sDefault = _drawValue (aChoices, sName);
      if (ret.getDef (sName) == null)
        ret.m_aDefs.add (new AttDef (sName, aType, sMode, sDefault));
    }
    final int nSpecified = _draw (aChoices, 5);
    for (int i = 0; i < nSpecified; i++)
    {
      final String sName = NAMES[_draw (aChoices, NAMES.length - 1)];
      final String sValue = _drawValue (aChoices, sName);
      if (ret.getSpecified (sName) == null)
        ret.m_aSpecified.add (new Attr (sName, sValue));
    }
    // with namespace processing, used prefixes are declared
    if (ret.m_bNamespaces)
      for (final String sPrefix : _getUnboundPrefixes (ret))
        ret.m_aSpecified.add (new Attr ("xmlns:" + sPrefix, "urn:" + sPrefix));
    return ret;
  };

  private static int _draw (@NonNull final ChoiceSequence aChoices, final int nMax)
  {
    return (int) aChoices.draw (nMax);
  }

  private static boolean _isNamespaceDecl (@NonNull final String sQName)
  {
    return sQName.equals ("xmlns") || sQName.startsWith ("xmlns:");
  }

  @NonNull
  private static String _prefix (@NonNull final String sQName)
  {
    final int nColon = sQName.indexOf (':');
    return nColon < 0 ? "" : sQName.substring (0, nColon);
  }

  @NonNull
  private static String _localPart (@NonNull final String sQName)
  {
    return sQName.substring (sQName.indexOf (':') + 1);
  }

  @NonNull
  private static String _drawValue (@NonNull final ChoiceSequence aChoices, @NonNull final String sName)
  {
    // namespace declarations get namespace names (the default namespace may be undeclared)
    if (sName.startsWith ("xmlns:"))
      return _draw (aChoices, 1) == 0 ? "urn:1" : "urn:2";
    if (sName.equals ("xmlns"))
      return _draw (aChoices, 1) == 0 ? "urn:1" : "";
    final StringBuilder aSB = new StringBuilder ();
    final int nPieces = _draw (aChoices, 4);
    for (int i = 0; i < nPieces; i++)
      aSB.append (VALUE_PIECES[_draw (aChoices, VALUE_PIECES.length - 1)]);
    return aSB.toString ();
  }

  /**
   * @return The prefixes a and b that are used by the attributes present in the start tag (specified
   *         or defaulted) but not declared there
   */
  @NonNull
  private static List <String> _getUnboundPrefixes (@NonNull final Sample aSample)
  {
    final List <String> aPresent = new ArrayList <> ();
    for (final Attr aAttr : aSample.m_aSpecified)
      aPresent.add (aAttr.qName ());
    for (final AttDef aDef : aSample.m_aDefs)
      if (aDef.hasDefault () && aSample.getSpecified (aDef.name ()) == null)
        aPresent.add (aDef.name ());
    final List <String> ret = new ArrayList <> ();
    for (final String sName : aPresent)
    {
      final String sPrefix = _prefix (sName);
      if (!sPrefix.isEmpty () && !sPrefix.equals ("xmlns") && !aPresent.contains ("xmlns:" + sPrefix) && !ret.contains (sPrefix))
        ret.add (sPrefix);
    }
    return ret;
  }

  /**
   * Attribute-value normalisation of XML 1.0 section 3.3.3 for values without references.
   */
  @NonNull
  private static String _normalise (@NonNull final String sRaw, final boolean bTokenized)
  {
    String ret = StringReplace.replaceAll (StringReplace.replaceAll (sRaw, '\t', ' '), '\n', ' ');
    if (bTokenized)
    {
      ret = ret.trim ();
      while (ret.contains ("  "))
        ret = ret.replace ("  ", " ");
    }
    return ret;
  }

  /**
   * @return The expected attributes by qualified name.
   */
  @NonNull
  private static Map <String, Expected> _expected (@NonNull final Sample aSample)
  {
    // XML 1.0 section 3.3: specified attributes, then the defaults of the attributes not specified
    final Map <String, Expected> aPlain = new LinkedHashMap <> ();
    for (final Attr aAttr : aSample.m_aSpecified)
    {
      final AttDef aDef = aSample.getDef (aAttr.qName ());
      aPlain.put (aAttr.qName (),
                  new Expected ("",
                                null,
                                _normalise (aAttr.rawValue (), aDef != null && aDef.isTokenized ()),
                                aDef != null ? aDef.type ()[1] : "CDATA",
                                true,
                                aDef != null));
    }
    for (final AttDef aDef : aSample.m_aDefs)
      if (aDef.hasDefault () && !aPlain.containsKey (aDef.name ()))
        aPlain.put (aDef.name (),
                    new Expected ("",
                                  null,
                                  _normalise (aDef.rawDefault (), aDef.isTokenized ()),
                                  aDef.type ()[1],
                                  false,
                                  true));
    if (!aSample.m_bNamespaces)
      return aPlain;

    // Namespaces in XML: the declarations (also defaulted ones) bind the prefixes
    final Map <String, String> aScope = new HashMap <> ();
    for (final Map.Entry <String, Expected> aEntry : aPlain.entrySet ())
      if (_isNamespaceDecl (aEntry.getKey ()))
        aScope.put (aEntry.getKey ().equals ("xmlns") ? "" : _localPart (aEntry.getKey ()), aEntry.getValue ().value ());
    final Map <String, Expected> ret = new LinkedHashMap <> ();
    final Set <String> aExpandedNames = new HashSet <> ();
    for (final Map.Entry <String, Expected> aEntry : aPlain.entrySet ())
    {
      final String sQName = aEntry.getKey ();
      final Expected aExp = aEntry.getValue ();
      final String sURI;
      final String sLocal;
      if (_isNamespaceDecl (sQName))
      {
        // SAX2: only reported with namespace-prefixes; in the xmlns namespace with xmlns-uris
        if (!aSample.m_bNamespacePrefixes)
          continue;
        sURI = aSample.m_bXmlnsURIs ? XMLNS_NS : "";
        sLocal = aSample.m_bXmlnsURIs ? _localPart (sQName) : null;
      }
      else
      {
        final String sPrefix = _prefix (sQName);
        sURI = sPrefix.isEmpty () ? "" : aScope.get (sPrefix);
        sLocal = _localPart (sQName);
        // two prefixes bound to the same namespace name: not namespace well-formed
        PropertyAssume.that (sURI.isEmpty () || aExpandedNames.add (sURI + "}" + sLocal));
      }
      ret.put (sQName, new Expected (sURI, sLocal, aExp.value (), aExp.type (), aExp.specified (), aExp.declared ()));
    }
    return ret;
  }

  private static void _assertThrows (@NonNull final Class <? extends RuntimeException> aExpected,
                                     @NonNull final String sWhat,
                                     @NonNull final Runnable aAction)
  {
    try
    {
      aAction.run ();
      fail (sWhat + ": " + aExpected.getSimpleName () + " expected");
    }
    catch (final RuntimeException ex)
    {
      assertEquals (sWhat, aExpected, ex.getClass ());
    }
  }

  private static void _checkAttributes (@NonNull final Attributes2 aAttrs,
                                        @NonNull final Sample aSample,
                                        @NonNull final Map <String, Expected> aExpected)
  {
    final int nLength = aAttrs.getLength ();
    assertEquals ("length", aExpected.size (), nLength);
    final Set <String> aSeenQNames = new HashSet <> ();
    for (int i = 0; i < nLength; i++)
    {
      final String sQName = aAttrs.getQName (i);
      assertTrue ("duplicate " + sQName, aSeenQNames.add (sQName));
      final Expected aExp = aExpected.get (sQName);
      assertNotNull ("unexpected attribute " + sQName, aExp);
      final String sWhat = "attribute " + i + " " + sQName;
      assertEquals (sWhat + " URI", aExp.uri (), aAttrs.getURI (i));
      final String sLocal = aAttrs.getLocalName (i);
      if (aExp.localName () != null)
        assertEquals (sWhat + " local name", aExp.localName (), sLocal);
      else
        if (!aSample.m_bNamespaces)
        {
          // SAX: the empty string without namespace processing; the qualified name is the documented
          // choice of ph-xml-parser for compatibility with the JDK
          assertTrue (sWhat + " local name " + sLocal, sLocal.isEmpty () || sLocal.equals (sQName));
        }
      assertEquals (sWhat + " value", aExp.value (), aAttrs.getValue (i));
      assertEquals (sWhat + " type", aExp.type (), aAttrs.getType (i));
      assertEquals (sWhat + " specified", Boolean.valueOf (aExp.specified ()), Boolean.valueOf (aAttrs.isSpecified (i)));
      assertEquals (sWhat + " declared", Boolean.valueOf (aExp.declared ()), Boolean.valueOf (aAttrs.isDeclared (i)));

      // lookups by qualified name
      assertEquals (sWhat + " getIndex (qName)", i, aAttrs.getIndex (sQName));
      assertEquals (sWhat + " getValue (qName)", aExp.value (), aAttrs.getValue (sQName));
      assertEquals (sWhat + " getType (qName)", aExp.type (), aAttrs.getType (sQName));
      assertEquals (sWhat + " isSpecified (qName)",
                    Boolean.valueOf (aExp.specified ()),
                    Boolean.valueOf (aAttrs.isSpecified (sQName)));
      assertEquals (sWhat + " isDeclared (qName)",
                    Boolean.valueOf (aExp.declared ()),
                    Boolean.valueOf (aAttrs.isDeclared (sQName)));

      // lookups by namespace name and local name: the first attribute with this pair (the pair is
      // not unique e.g. for xmlns:x and x without xmlns-uris)
      final String sURI = aAttrs.getURI (i);
      int nFirst = -1;
      for (int j = 0; j < nLength && nFirst < 0; j++)
        if (aAttrs.getURI (j).equals (sURI) && aAttrs.getLocalName (j).equals (sLocal))
          nFirst = j;
      final int nIndex = aAttrs.getIndex (sURI, sLocal);
      assertEquals (sWhat + " getIndex (uri, localName)", nFirst, nIndex);
      assertEquals (sWhat + " getValue (uri, localName)", aAttrs.getValue (nIndex), aAttrs.getValue (sURI, sLocal));
      assertEquals (sWhat + " getType (uri, localName)", aAttrs.getType (nIndex), aAttrs.getType (sURI, sLocal));
      assertEquals (sWhat + " isSpecified (uri, localName)",
                    Boolean.valueOf (aAttrs.isSpecified (nIndex)),
                    Boolean.valueOf (aAttrs.isSpecified (sURI, sLocal)));
      assertEquals (sWhat + " isDeclared (uri, localName)",
                    Boolean.valueOf (aAttrs.isDeclared (nIndex)),
                    Boolean.valueOf (aAttrs.isDeclared (sURI, sLocal)));
    }

    // indexes out of range: null, the Attributes2 methods throw
    for (final int nBad : new int [] { -1, nLength, nLength + 1 })
    {
      final String sWhat = "index " + nBad;
      assertNull (sWhat, aAttrs.getURI (nBad));
      assertNull (sWhat, aAttrs.getLocalName (nBad));
      assertNull (sWhat, aAttrs.getQName (nBad));
      assertNull (sWhat, aAttrs.getType (nBad));
      assertNull (sWhat, aAttrs.getValue (nBad));
      _assertThrows (ArrayIndexOutOfBoundsException.class, sWhat + " isDeclared", () -> aAttrs.isDeclared (nBad));
      _assertThrows (ArrayIndexOutOfBoundsException.class, sWhat + " isSpecified", () -> aAttrs.isSpecified (nBad));
    }

    // names that do not identify an attribute: -1 and null, the Attributes2 methods throw
    for (final String sBad : new String [] { "z", "a:z", "xmlns:z" })
    {
      assertEquals (sBad, -1, aAttrs.getIndex (sBad));
      assertNull (sBad, aAttrs.getValue (sBad));
      assertNull (sBad, aAttrs.getType (sBad));
      _assertThrows (IllegalArgumentException.class, sBad + " isDeclared", () -> aAttrs.isDeclared (sBad));
      _assertThrows (IllegalArgumentException.class, sBad + " isSpecified", () -> aAttrs.isSpecified (sBad));
    }
    for (final String sBadURI : new String [] { "urn:none", "urn:1" })
    {
      final String sWhat = "{" + sBadURI + "}z";
      assertEquals (sWhat, -1, aAttrs.getIndex (sBadURI, "z"));
      assertNull (sWhat, aAttrs.getValue (sBadURI, "z"));
      assertNull (sWhat, aAttrs.getType (sBadURI, "z"));
      _assertThrows (IllegalArgumentException.class, sWhat + " isDeclared", () -> aAttrs.isDeclared (sBadURI, "z"));
      _assertThrows (IllegalArgumentException.class, sWhat + " isSpecified", () -> aAttrs.isSpecified (sBadURI, "z"));
    }
  }

  @Test
  public void testAttributesEqualReference ()
  {
    new PropertyChecker ().setTries (1000).forAll (SAMPLES, aSample -> {
      final Map <String, Expected> aExpected = _expected (aSample);
      final PhXmlXMLReader aReader = new PhXmlXMLReader (aSample.m_eFlavour);
      aReader.setFeature ("http://xml.org/sax/features/namespaces", aSample.m_bNamespaces);
      aReader.setFeature ("http://xml.org/sax/features/namespace-prefixes", aSample.m_bNamespacePrefixes);
      aReader.setFeature ("http://xml.org/sax/features/xmlns-uris", aSample.m_bXmlnsURIs);
      aReader.setFeature ("http://xml.org/sax/features/validation", aSample.m_bValidating);
      final List <String> aChecked = new ArrayList <> ();
      aReader.setContentHandler (new DefaultHandler ()
      {
        @Override
        public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
        {
          if (!(aAttrs instanceof final Attributes2 aAttrs2))
            throw new AssertionError ("Attributes2 expected");
          _checkAttributes (aAttrs2, aSample, aExpected);
          aChecked.add (sQName);
        }
      });
      // validity errors are reported to the error handler and do not matter here
      aReader.setErrorHandler (new DefaultHandler ());
      aReader.parse (new InputSource (new NonBlockingStringReader (aSample.getDocument ())));
      assertEquals (List.of ("e"), aChecked);
    });
  }
}
