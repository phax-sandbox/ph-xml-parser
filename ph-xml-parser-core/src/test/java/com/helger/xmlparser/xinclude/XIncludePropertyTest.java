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
package com.helger.xmlparser.xinclude;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParserFactory;

import org.jspecify.annotations.NonNull;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.xml.sax.Attributes;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.sax.PhXmlXMLReader;

/**
 * Property based test of XInclude through SAX against the JDK parser with
 * <code>setXIncludeAware (true)</code>. Each try writes a small set of documents that include each
 * other without cycles (whole documents, shorthand pointers to DTD IDs, <code>element()</code>
 * child sequences, text includes, missing resources, fallbacks, <code>xml:lang</code> for the
 * language fix-up) and compares the outcome (accepted or fatal error) and the result infoset with
 * the JDK, for both flavours.
 * <p>
 * The generator leaves out what <code>docs/jdk-differences.md</code> lists as JDK deviations:
 * shorthand pointers to <code>xml:id</code>, references to the including document, default
 * namespaces (undeclaration below the include parent), an own <code>xml:base</code> on an included
 * element, <code>parse="text"</code> with an <code>xpointer</code>, the locator, and
 * <code>xml:lang</code> below the document element and <code>xpointer</code>s into documents that
 * include XML themselves (the JDK lets the language and base URI of an element that has ended leak
 * into the fix-ups of the selected element). XPointers on such acquired infosets are covered by the
 * W3C XInclude suite and the unit tests.
 *
 * @author Philip Helger
 */
public final class XIncludePropertyTest
{
  private static final String XI_NS = "http://www.w3.org/2001/XInclude";
  private static final String REJECTED = "rejected";
  private static final int DOCS = 3;
  private static final String [] NAMES = { "a", "b", "c" };
  private static final String [] LANGS = { "en", "de", "EN", "" };

  @Rule
  public final TemporaryFolder m_aTempDir = new TemporaryFolder ();

  /** The documents of one try: index 0 is parsed, document i only includes documents j > i */
  private record DocSet (@NonNull List <String> docs, @NonNull String text)
  {}

  /** Records the result infoset: elements by URI and local name, sorted attributes, merged text */
  private static final class FormRecorder extends DefaultHandler2
  {
    private final StringBuilder m_aSB = new StringBuilder ();
    private final StringBuilder m_aText = new StringBuilder ();
    private int m_nDepth;
    private boolean m_bInDTD;

    private void _flushText ()
    {
      if (!m_aText.isEmpty ())
      {
        m_aSB.append ('\'').append (m_aText).append ('\'');
        m_aText.setLength (0);
      }
    }

    @Override
    public void startDTD (final String sName, final String sPublicId, final String sSystemId)
    {
      m_bInDTD = true;
    }

    @Override
    public void endDTD ()
    {
      m_bInDTD = false;
    }

    @Override
    public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
    {
      _flushText ();
      final List <String> aList = new ArrayList <> ();
      for (int i = 0; i < aAttrs.getLength (); i++)
        if (!XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (aAttrs.getURI (i)) && !aAttrs.getQName (i).startsWith ("xmlns"))
          aList.add ("{" + aAttrs.getURI (i) + "}" + aAttrs.getLocalName (i) + "=" + aAttrs.getValue (i));
      aList.sort (null);
      m_aSB.append ("<{").append (sURI).append ('}').append (sLocalName).append (aList).append ('>');
      m_nDepth++;
    }

    @Override
    public void endElement (final String sURI, final String sLocalName, final String sQName)
    {
      _flushText ();
      m_nDepth--;
      m_aSB.append ("</").append (sLocalName).append ('>');
    }

    @Override
    public void characters (final char [] aCh, final int nStart, final int nLength)
    {
      if (m_nDepth > 0)
        m_aText.append (aCh, nStart, nLength);
    }

    @Override
    public void ignorableWhitespace (final char [] aCh, final int nStart, final int nLength)
    {
      characters (aCh, nStart, nLength);
    }

    @Override
    public void comment (final char [] aCh, final int nStart, final int nLength)
    {
      if (!m_bInDTD && m_nDepth > 0)
      {
        _flushText ();
        m_aSB.append ("<!--").append (aCh, nStart, nLength).append ("-->");
      }
    }

    @Override
    public void processingInstruction (final String sTarget, final String sData)
    {
      if (m_nDepth > 0)
      {
        _flushText ();
        m_aSB.append ("<?").append (sTarget).append (' ').append (sData).append ("?>");
      }
    }

    @NonNull
    String getResult ()
    {
      _flushText ();
      return m_aSB.toString ();
    }
  }

  private static int _draw (@NonNull final ChoiceSequence aCS, final int nMax)
  {
    return (int) aCS.draw (nMax);
  }

  private static void _drawInclude (@NonNull final ChoiceSequence aCS, final int nDoc, @NonNull final StringBuilder aSB)
  {
    aSB.append ("<xi:include");
    // the last document has no other document to include
    final int nKind = nDoc == DOCS - 1 ? _draw (aCS, 1) : _draw (aCS, 5);
    if (nKind == 0)
      aSB.append (" href='t.txt' parse='text'");
    else
      if (nKind == 1)
        aSB.append (" href='nope.xml'");
      else
      {
        // kind 2: the whole document; 3 to 5: an xpointer, only into the last document: the JDK hands
        // the selected element xml:base and xml:lang of an element included before it
        final int nTarget = nKind == 2 ? nDoc + 1 + _draw (aCS, DOCS - nDoc - 2) : DOCS - 1;
        aSB.append (" href='d").append (nTarget).append (".xml'");
        switch (nKind)
        {
          case 3:
            aSB.append (" xpointer='id").append (nTarget).append ('_').append (_draw (aCS, 3)).append ('\'');
            break;
          case 4:
            aSB.append (" xpointer='element(/1");
            for (int i = _draw (aCS, 2); i > 0; i--)
              aSB.append ('/').append (1 + _draw (aCS, 2));
            aSB.append (")'");
            break;
          case 5:
            aSB.append (" xpointer='id").append (nTarget).append ('_').append (_draw (aCS, 3)).append ("/1'");
            break;
          default:
            break;
        }
      }
    if (_draw (aCS, 1) == 0)
    {
      aSB.append ("><xi:fallback>");
      if (_draw (aCS, 1) == 0)
        aSB.append ("<fb>F</fb>");
      else
        aSB.append ("F");
      aSB.append ("</xi:fallback></xi:include>");
    }
    else
      aSB.append ("/>");
  }

  private static void _drawElementRecursive (@NonNull final ChoiceSequence aCS,
                                             final int nDoc,
                                             final int nLevel,
                                             @NonNull final int [] aIDs,
                                             @NonNull final StringBuilder aSB)
  {
    final String sName = NAMES[_draw (aCS, NAMES.length - 1)];
    aSB.append ('<').append (sName);
    if (aIDs[0] <= 3 && _draw (aCS, 1) == 0)
      aSB.append (" id='id").append (nDoc).append ('_').append (aIDs[0]++).append ('\'');
    // only on document elements: the JDK takes the xml:lang of an element that ended before the
    // included one (such as a preceding sibling) as the language of the included element
    if (nLevel == 0 && _draw (aCS, 1) == 0)
      aSB.append (" xml:lang='").append (LANGS[_draw (aCS, LANGS.length - 1)]).append ('\'');
    if (nLevel == 0)
      aSB.append (" xmlns:xi='" + XI_NS + "'");
    aSB.append ('>');
    final int nChildren = nLevel >= 3 ? 0 : _draw (aCS, 3);
    for (int i = 0; i < nChildren; i++)
      switch (_draw (aCS, 4))
      {
        case 0:
          aSB.append ("t").append (_draw (aCS, 9));
          break;
        case 1:
          aSB.append ("<!--c").append (_draw (aCS, 9)).append ("-->");
          break;
        case 2:
          _drawInclude (aCS, nDoc, aSB);
          break;
        default:
          _drawElementRecursive (aCS, nDoc, nLevel + 1, aIDs, aSB);
          break;
      }
    aSB.append ("</").append (sName).append ('>');
  }

  @NonNull
  private static IGenerator <DocSet> _docSets ()
  {
    return aCS -> {
      final List <String> aDocs = new ArrayList <> ();
      for (int i = 0; i < DOCS; i++)
      {
        final StringBuilder aSB = new StringBuilder ();
        aSB.append ("<!DOCTYPE r [");
        for (final String sName : NAMES)
          aSB.append ("<!ATTLIST ").append (sName).append (" id ID #IMPLIED>");
        aSB.append ("]>");
        _drawElementRecursive (aCS, i, 0, new int [1], aSB);
        aDocs.add (aSB.toString ());
      }
      return new DocSet (aDocs, "text " + _draw (aCS, 9));
    };
  }

  @NonNull
  private static String _parseJdk (@NonNull final File aFile) throws Exception
  {
    final SAXParserFactory aSPF = SAXParserFactory.newDefaultInstance ();
    aSPF.setNamespaceAware (true);
    aSPF.setXIncludeAware (true);
    final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
    return _parse (aReader, aFile);
  }

  @NonNull
  private static String _parseOwn (@NonNull final File aFile, @NonNull final EParserFlavour eFlavour) throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader (eFlavour);
    aReader.setFeature (PhXmlXMLReader.FEATURE_XINCLUDE, true);
    return _parse (aReader, aFile);
  }

  @NonNull
  private static String _parse (@NonNull final XMLReader aReader, @NonNull final File aFile) throws Exception
  {
    final FormRecorder aRec = new FormRecorder ();
    aReader.setContentHandler (aRec);
    aReader.setProperty ("http://xml.org/sax/properties/lexical-handler", aRec);
    aReader.setErrorHandler (new DefaultHandler2 ()
    {
      @Override
      public void fatalError (final SAXParseException ex) throws SAXException
      {
        throw ex;
      }
    });
    try
    {
      aReader.parse (aFile.toURI ().toString ());
    }
    catch (final SAXException | IOException ex)
    {
      return REJECTED;
    }
    return aRec.getResult ();
  }

  @Test
  public void testSameResultAsJdk ()
  {
    final AtomicInteger aRejected = new AtomicInteger ();
    final AtomicInteger aIncluded = new AtomicInteger ();
    final AtomicInteger aLangFixup = new AtomicInteger ();
    new PropertyChecker ().setTries (500).forAll (_docSets (), aSet -> {
      final File aDir = m_aTempDir.newFolder ();
      for (int i = 0; i < DOCS; i++)
        Files.writeString (new File (aDir, "d" + i + ".xml").toPath (), aSet.docs ().get (i), StandardCharsets.UTF_8);
      Files.writeString (new File (aDir, "t.txt").toPath (), aSet.text (), StandardCharsets.UTF_8);
      final File aMain = new File (aDir, "d0.xml");
      final String sExpected = _parseJdk (aMain);
      for (final EParserFlavour eFlavour : EParserFlavour.values ())
        assertEquals (aSet.docs () + " " + eFlavour, sExpected, _parseOwn (aMain, eFlavour));
      if (sExpected.equals (REJECTED))
        aRejected.incrementAndGet ();
      if (sExpected.contains ("namespace}base="))
        aIncluded.incrementAndGet ();
      if (sExpected.contains ("namespace}lang=, ") || sExpected.contains ("namespace}lang=]"))
        aLangFixup.incrementAndGet ();
    });
    // the generator must keep producing the interesting cases
    assertTrue ("rejected: " + aRejected, aRejected.get () >= 30);
    assertTrue ("included XML: " + aIncluded, aIncluded.get () >= 20);
    assertTrue ("xml:lang=\"\" fix-ups: " + aLangFixup, aLangFixup.get () >= 20);
  }
}
