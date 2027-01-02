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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Property based test of namespace processing through SAX. Random element trees with random
 * namespace declarations (default and prefixed, redeclarations, <code>xmlns=""</code>, prefixed
 * elements and attributes, reserved prefixes and namespace names) are parsed with all combinations
 * of the namespace-prefixes and xmlns-uris features. The reference is a scope model written from
 * Namespaces in XML 1.0 (Third Edition) and the SAX2 ContentHandler/Attributes Javadoc: it decides
 * whether the document is namespace well-formed and gives the expected startElement/endElement
 * events (URI, local name, qualified name, attributes) and the start/endPrefixMapping events (as a
 * set directly before startElement and directly after endElement).
 *
 * @author Philip Helger
 */
public final class NamespaceScopingPropertyTest
{
  private static final String XML_NS = XMLConstants.XML_NS_URI;
  private static final String XMLNS_NS = XMLConstants.XMLNS_ATTRIBUTE_NS_URI;
  private static final String [] URIS = { "urn:u1", "urn:u2", "http://example.org/u3" };
  private static final String REJECTED = "rejected";
  private static final String START_MAPPING = "start-mapping ";
  private static final String END_MAPPING = "end-mapping ";
  /** The local name of a namespace declaration attribute, when it is not compared */
  private static final String UNCHECKED_LOCAL_NAME = "?";
  /** The depth argument of the document element */
  private static final int ROOT_DEPTH = 3;
  /**
   * The number of extra declarations on the document element of padded documents: more than the
   * scanner looks up without an index
   */
  private static final int PADDING_DECLS = 70;

  /** One attribute of a start tag (namespace declarations included) */
  private record Attr (@NonNull String qName, @NonNull String value)
  {}

  /** An element of a random document */
  private static final class Elem
  {
    private final String m_sQName;
    private final List <Attr> m_aAttrs = new ArrayList <> ();
    private final List <Elem> m_aChildren = new ArrayList <> ();

    Elem (@NonNull final String sQName)
    {
      m_sQName = sQName;
    }

    void appendRecursive (@NonNull final StringBuilder aSB)
    {
      aSB.append ('<').append (m_sQName);
      for (final Attr aAttr : m_aAttrs)
        aSB.append (' ').append (aAttr.qName ()).append ("=\"").append (aAttr.value ()).append ('"');
      if (m_aChildren.isEmpty ())
        aSB.append ("/>");
      else
      {
        aSB.append ('>');
        for (final Elem aChild : m_aChildren)
          aChild.appendRecursive (aSB);
        aSB.append ("</").append (m_sQName).append ('>');
      }
    }

    @Override
    public String toString ()
    {
      final StringBuilder aSB = new StringBuilder ();
      appendRecursive (aSB);
      return aSB.toString ();
    }
  }

  /** Thrown by the reference model for a document that is not namespace well-formed */
  private static final class NotNamespaceWellFormedException extends Exception
  {
    NotNamespaceWellFormedException (@NonNull final String sMsg)
    {
      super (sMsg);
    }
  }

  /** Records the namespace related SAX events */
  private static final class NamespaceEventRecorder extends DefaultHandler
  {
    private final List <String> m_aEvents = new ArrayList <> ();
    private final boolean m_bXmlnsURIs;

    NamespaceEventRecorder (final boolean bXmlnsURIs)
    {
      m_bXmlnsURIs = bXmlnsURIs;
    }

    @Override
    public void startPrefixMapping (final String sPrefix, final String sURI)
    {
      m_aEvents.add (START_MAPPING + sPrefix + "=" + sURI);
    }

    @Override
    public void endPrefixMapping (final String sPrefix)
    {
      m_aEvents.add (END_MAPPING + sPrefix);
    }

    @Override
    public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
    {
      final List <String> aDescs = new ArrayList <> ();
      for (int i = 0; i < aAttrs.getLength (); i++)
      {
        final String sAttrQName = aAttrs.getQName (i);
        final boolean bDecl = sAttrQName.equals ("xmlns") || sAttrQName.startsWith ("xmlns:");
        // the local name of a namespace declaration is only defined when it is in the xmlns
        // namespace
        final String sLocal = bDecl && !m_bXmlnsURIs ? UNCHECKED_LOCAL_NAME : aAttrs.getLocalName (i);
        aDescs.add (_attrDesc (aAttrs.getURI (i), sLocal, sAttrQName, aAttrs.getValue (i)));
      }
      Collections.sort (aDescs);
      m_aEvents.add ("start {" + sURI + "}" + sLocalName + " " + sQName + " " + aDescs);
    }

    @Override
    public void endElement (final String sURI, final String sLocalName, final String sQName)
    {
      m_aEvents.add ("end {" + sURI + "}" + sLocalName + " " + sQName);
    }

    /**
     * @return The events, with every run of consecutive start or end prefix mapping events sorted
     *         (their order is not specified)
     */
    @NonNull
    List <String> getEvents ()
    {
      final List <String> ret = new ArrayList <> (m_aEvents);
      int i = 0;
      while (i < ret.size ())
      {
        final String sEvent = ret.get (i);
        final String sKind = sEvent.startsWith (START_MAPPING) ? START_MAPPING
                                                               : sEvent.startsWith (END_MAPPING) ? END_MAPPING : null;
        int j = i + 1;
        if (sKind != null)
        {
          while (j < ret.size () && ret.get (j).startsWith (sKind))
            j++;
          Collections.sort (ret.subList (i, j));
        }
        i = j;
      }
      return ret;
    }
  }

  @NonNull
  private static String _attrDesc (@NonNull final String sURI,
                                   @NonNull final String sLocal,
                                   @NonNull final String sQName,
                                   @NonNull final String sValue)
  {
    return "{" + sURI + "}" + sLocal + "|" + sQName + "=" + sValue;
  }

  private static boolean _isQName (@NonNull final String sName)
  {
    final int nColon = sName.indexOf (':');
    if (nColon < 0)
      return true;
    return nColon > 0 && nColon < sName.length () - 1 && sName.indexOf (':', nColon + 1) < 0;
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

  private static boolean _isNamespaceDecl (@NonNull final String sQName)
  {
    return sQName.equals ("xmlns") || sQName.startsWith ("xmlns:");
  }

  private static int _draw (@NonNull final ChoiceSequence aChoices, final int nMax)
  {
    return (int) aChoices.draw (nMax);
  }

  @NonNull
  private static String _drawURI (@NonNull final ChoiceSequence aChoices)
  {
    return URIS[_draw (aChoices, URIS.length - 1)];
  }

  /**
   * @return A local name with a prefix: no prefix or a prefix declared in scope; if faults are
   *         allowed rarely an undeclared prefix, a reserved prefix or a name that is no QName
   */
  @NonNull
  private static String _drawPrefixedName (@NonNull final ChoiceSequence aChoices,
                                           @NonNull final String sLocal,
                                           @NonNull final List <String> aDeclaredPrefixes,
                                           final boolean bElement,
                                           final boolean bFaults)
  {
    final int n = _draw (aChoices, bFaults ? 9 : 8);
    if (n <= 3 || n <= 8 && aDeclaredPrefixes.isEmpty ())
      return sLocal;
    if (n <= 8)
      return aDeclaredPrefixes.get (_draw (aChoices, aDeclaredPrefixes.size () - 1)) + ":" + sLocal;
    return switch (_draw (aChoices, 4))
    {
      case 0 -> "a:" + sLocal;
      case 1 -> "c:" + sLocal;
      case 2 -> "xml:" + sLocal;
      case 3 -> bElement ? "xmlns:" + sLocal : "a:" + sLocal + ":z";
      default -> "a:" + sLocal + ":z";
    };
  }

  /**
   * @return A namespace declaration: a valid one; if faults are allowed rarely one that violates a
   *         namespace constraint
   */
  @NonNull
  private static Attr _drawNamespaceDecl (@NonNull final ChoiceSequence aChoices,
                                          final boolean bXmlPrefixDecl,
                                          final boolean bFaults)
  {
    final int n = _draw (aChoices, bFaults ? 19 : 18);
    if (n <= 5)
      return new Attr ("xmlns:a", _drawURI (aChoices));
    if (n <= 11)
      return new Attr ("xmlns:b", _drawURI (aChoices));
    if (n <= 14)
      return new Attr ("xmlns", _drawURI (aChoices));
    if (n <= 16)
      return new Attr ("xmlns", "");
    if (n <= 18)
      return bXmlPrefixDecl ? new Attr ("xmlns:xml", XML_NS) : new Attr ("xmlns:a", _drawURI (aChoices));
    return switch (_draw (aChoices, 6))
    {
      case 0 -> new Attr ("xmlns:a", "");
      case 1 -> new Attr ("xmlns:xml", _drawURI (aChoices));
      case 2 -> new Attr ("xmlns:a", XML_NS);
      case 3 -> new Attr ("xmlns:xmlns", XMLNS_NS);
      case 4 -> new Attr ("xmlns", XML_NS);
      case 5 -> new Attr ("xmlns:b", XMLNS_NS);
      default -> new Attr ("xmlns", XMLNS_NS);
    };
  }

  @NonNull
  private static Elem _drawElementRecursive (@NonNull final ChoiceSequence aChoices,
                                             final int nDepth,
                                             @NonNull final List <String> aOuterPrefixes,
                                             final boolean bXmlPrefixDecl,
                                             final boolean bFaults,
                                             final boolean bPadded)
  {
    final List <Attr> aDecls = new ArrayList <> ();
    final List <String> aPrefixes = new ArrayList <> (aOuterPrefixes);
    final Set <String> aQNames = new HashSet <> ();
    if (bPadded && nDepth == ROOT_DEPTH)
      for (int i = 0; i < PADDING_DECLS; i++)
      {
        // each with a namespace of its own, so that their attributes have distinct expanded names
        aDecls.add (new Attr ("xmlns:p" + i, "urn:pad" + i));
        aQNames.add ("xmlns:p" + i);
        aPrefixes.add ("p" + i);
      }
    final int nDecls = _draw (aChoices, 2);
    for (int i = 0; i < nDecls; i++)
    {
      final Attr aDecl = _drawNamespaceDecl (aChoices, bXmlPrefixDecl, bFaults);
      // without faults no duplicate attributes
      if (!aQNames.add (aDecl.qName ()) && !bFaults)
        continue;
      aDecls.add (aDecl);
      final String sPrefix = _localPart (aDecl.qName ());
      if (aDecl.qName ().startsWith ("xmlns:") && !aPrefixes.contains (sPrefix))
        aPrefixes.add (sPrefix);
    }
    final Elem ret = new Elem (_drawPrefixedName (aChoices,
                                                  _draw (aChoices, 1) == 0 ? "e" : "f",
                                                  aPrefixes,
                                                  true,
                                                  bFaults));
    // padded: also more prefixed attributes than the scanner compares pairwise
    final int nAttrs = _draw (aChoices, bPadded ? 24 : 2);
    for (int i = 0; i < nAttrs; i++)
    {
      final String sQName = _drawPrefixedName (aChoices, _draw (aChoices, 1) == 0 ? "x" : "y", aPrefixes, false, bFaults);
      if (aQNames.add (sQName) || bFaults)
        ret.m_aAttrs.add (new Attr (sQName, "v" + i));
    }
    for (final Attr aDecl : aDecls)
      ret.m_aAttrs.add (_draw (aChoices, ret.m_aAttrs.size ()), aDecl);
    if (nDepth > 0)
    {
      final int nChildren = _draw (aChoices, 3);
      for (int i = 0; i < nChildren; i++)
        ret.m_aChildren.add (_drawElementRecursive (aChoices, nDepth - 1, aPrefixes, bXmlPrefixDecl, bFaults, bPadded));
    }
    return ret;
  }

  @NonNull
  private static IGenerator <Elem> _documents (final boolean bXmlPrefixDecl, final boolean bPadded)
  {
    // a third of the documents may contain faults: namespace constraint violations, undeclared
    // prefixes, names that are no QNames, duplicate attributes
    return aChoices -> _drawElementRecursive (aChoices,
                                              ROOT_DEPTH,
                                              List.of (),
                                              bXmlPrefixDecl,
                                              _draw (aChoices, 2) == 2,
                                              bPadded);
  }

  /**
   * The reference model: Namespaces in XML 1.0 (Third Edition) sections 3 to 6 and the SAX2
   * ContentHandler Javadoc.
   */
  private static void _expectRecursive (@NonNull final Elem aElem,
                                        @NonNull final Map <String, String> aOuterScope,
                                        final boolean bNamespacePrefixes,
                                        final boolean bXmlnsURIs,
                                        @NonNull final List <String> aEvents) throws NotNamespaceWellFormedException
  {
    // XML 1.0 WFC Unique Att Spec
    final Set <String> aQNames = new HashSet <> ();
    for (final Attr aAttr : aElem.m_aAttrs)
      if (!aQNames.add (aAttr.qName ()))
        throw new NotNamespaceWellFormedException ("duplicate attribute " + aAttr.qName ());

    // section 3: declarations, with the constraints on the reserved prefixes and namespace names
    final Map <String, String> aScope = new HashMap <> (aOuterScope);
    final List <String> aMappings = new ArrayList <> ();
    for (final Attr aAttr : aElem.m_aAttrs)
    {
      final String sQName = aAttr.qName ();
      final String sURI = aAttr.value ();
      if (sQName.equals ("xmlns"))
      {
        if (sURI.equals (XML_NS) || sURI.equals (XMLNS_NS))
          throw new NotNamespaceWellFormedException ("reserved namespace name as default namespace");
        aScope.put ("", sURI);
        aMappings.add (START_MAPPING + "=" + sURI);
      }
      else
        if (sQName.startsWith ("xmlns:"))
        {
          final String sPrefix = _localPart (sQName);
          if (sPrefix.equals ("xmlns"))
            throw new NotNamespaceWellFormedException ("prefix xmlns declared");
          if (sPrefix.equals ("xml") ? !sURI.equals (XML_NS) : sURI.equals (XML_NS))
            throw new NotNamespaceWellFormedException ("prefix xml and its namespace name not bound together");
          if (sURI.equals (XMLNS_NS))
            throw new NotNamespaceWellFormedException ("xmlns namespace name declared");
          // section 5: no undeclaring of prefixes in 1.0
          if (sURI.isEmpty ())
            throw new NotNamespaceWellFormedException ("empty namespace name for a prefix");
          aScope.put (sPrefix, sURI);
          // ContentHandler.startPrefixMapping: never events for the prefix xml
          if (!sPrefix.equals ("xml"))
            aMappings.add (START_MAPPING + sPrefix + "=" + sURI);
        }
    }

    // section 6.1 and 7: the element name
    if (!_isQName (aElem.m_sQName))
      throw new NotNamespaceWellFormedException ("element name is no QName");
    final String sElemPrefix = _prefix (aElem.m_sQName);
    if (sElemPrefix.equals ("xmlns"))
      throw new NotNamespaceWellFormedException ("element with prefix xmlns");
    final String sElemURI = aScope.get (sElemPrefix);
    if (sElemURI == null)
      throw new NotNamespaceWellFormedException ("unbound element prefix " + sElemPrefix);

    // section 6.2 and 6.3: attributes
    final Set <String> aExpandedNames = new HashSet <> ();
    final List <String> aAttrDescs = new ArrayList <> ();
    for (final Attr aAttr : aElem.m_aAttrs)
    {
      final String sQName = aAttr.qName ();
      if (_isNamespaceDecl (sQName))
      {
        if (bNamespacePrefixes)
          aAttrDescs.add (_attrDesc (bXmlnsURIs ? XMLNS_NS : "",
                                     bXmlnsURIs ? _localPart (sQName) : UNCHECKED_LOCAL_NAME,
                                     sQName,
                                     aAttr.value ()));
        continue;
      }
      if (!_isQName (sQName))
        throw new NotNamespaceWellFormedException ("attribute name is no QName");
      final String sPrefix = _prefix (sQName);
      final String sURI = sPrefix.isEmpty () ? "" : aScope.get (sPrefix);
      if (sURI == null)
        throw new NotNamespaceWellFormedException ("unbound attribute prefix " + sPrefix);
      if (!sURI.isEmpty () && !aExpandedNames.add (sURI + "}" + _localPart (sQName)))
        throw new NotNamespaceWellFormedException ("duplicate expanded attribute name");
      aAttrDescs.add (_attrDesc (sURI, _localPart (sQName), sQName, aAttr.value ()));
    }
    Collections.sort (aAttrDescs);
    Collections.sort (aMappings);

    aEvents.addAll (aMappings);
    final String sElem = "{" + sElemURI + "}" + _localPart (aElem.m_sQName) + " " + aElem.m_sQName;
    aEvents.add ("start " + sElem + " " + aAttrDescs);
    for (final Elem aChild : aElem.m_aChildren)
      _expectRecursive (aChild, aScope, bNamespacePrefixes, bXmlnsURIs, aEvents);
    aEvents.add ("end " + sElem);
    final List <String> aEndMappings = new ArrayList <> ();
    for (final String sMapping : aMappings)
    {
      final String sPrefixAndURI = sMapping.substring (START_MAPPING.length ());
      aEndMappings.add (END_MAPPING + sPrefixAndURI.substring (0, sPrefixAndURI.indexOf ('=')));
    }
    Collections.sort (aEndMappings);
    aEvents.addAll (aEndMappings);
  }

  @NonNull
  private static List <String> _expected (@NonNull final Elem aRoot,
                                          final boolean bNamespacePrefixes,
                                          final boolean bXmlnsURIs)
  {
    final Map <String, String> aScope = new HashMap <> ();
    aScope.put ("xml", XML_NS);
    aScope.put ("", "");
    final List <String> ret = new ArrayList <> ();
    try
    {
      _expectRecursive (aRoot, aScope, bNamespacePrefixes, bXmlnsURIs, ret);
    }
    catch (final NotNamespaceWellFormedException ex)
    {
      return List.of (REJECTED);
    }
    return ret;
  }

  @NonNull
  private static List <String> _parse (@NonNull final String sXml,
                                       final boolean bNamespacePrefixes,
                                       final boolean bXmlnsURIs,
                                       @NonNull final EParserFlavour eFlavour) throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader (eFlavour);
    aReader.setFeature ("http://xml.org/sax/features/namespaces", true);
    aReader.setFeature ("http://xml.org/sax/features/namespace-prefixes", bNamespacePrefixes);
    aReader.setFeature ("http://xml.org/sax/features/xmlns-uris", bXmlnsURIs);
    final NamespaceEventRecorder aRecorder = new NamespaceEventRecorder (bXmlnsURIs);
    aReader.setContentHandler (aRecorder);
    try
    {
      aReader.parse (new InputSource (new NonBlockingStringReader (sXml)));
    }
    catch (final SAXParseException ex)
    {
      return List.of (REJECTED);
    }
    return aRecorder.getEvents ();
  }

  private static void _checkProperty (final boolean bXmlPrefixDecl, final boolean bPadded)
  {
    new PropertyChecker ().setTries (1000).forAll (_documents (bXmlPrefixDecl, bPadded),
                                   Generators.booleans (),
                                   Generators.booleans (),
                                   Generators.of (EParserFlavour.values ()),
                                   (aRoot, aNamespacePrefixes, aXmlnsURIs, eFlavour) -> {
                                     final String sXml = aRoot.toString ();
                                     final boolean bNamespacePrefixes = aNamespacePrefixes.booleanValue ();
                                     final boolean bXmlnsURIs = aXmlnsURIs.booleanValue ();
                                     final List <String> aExpected = _expected (aRoot, bNamespacePrefixes, bXmlnsURIs);
                                     final List <String> aActual = _parse (sXml, bNamespacePrefixes, bXmlnsURIs, eFlavour);
                                     assertEquals (sXml +
                                                   " namespace-prefixes=" +
                                                   bNamespacePrefixes +
                                                   " xmlns-uris=" +
                                                   bXmlnsURIs,
                                                   aExpected,
                                                   aActual);
                                   });
  }

  @Test
  public void testNamespaceScopingEqualsReferenceModel ()
  {
    _checkProperty (false, false);
  }

  @Test
  public void testNoPrefixMappingEventsForXmlPrefix ()
  {
    // the same property with documents that also declare the prefix xml (with its namespace name)
    _checkProperty (true, false);
  }

  @Test
  public void testManyBindingsAndPrefixedAttributes ()
  {
    // the same property with so many bindings in scope that the scanner looks the prefixes up in an
    // index, and with so many prefixed attributes that it finds duplicate expanded names with a set
    _checkProperty (false, true);
  }
}
