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

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import javax.xml.parsers.SAXParserFactory;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Records SAX events in a normalised textual form for comparisons: consecutive character data
 * (including ignorable white space) is merged, attributes are sorted, code points outside printable
 * ASCII are escaped.
 *
 * @author Philip Helger
 */
public final class SaxEventRecorder extends DefaultHandler2
{
  private final List <String> m_aEvents = new ArrayList <> ();
  private final StringBuilder m_aText = new StringBuilder ();
  private final boolean m_bWithDecls;
  private boolean m_bInDTD;
  private boolean m_bIgnoreGeneralEntities;

  public SaxEventRecorder (final boolean bWithDecls)
  {
    m_bWithDecls = bWithDecls;
  }

  @NonNull
  static String esc (@Nullable final String s)
  {
    if (s == null)
      return "null";
    final StringBuilder aSB = new StringBuilder ();
    s.codePoints ().forEach (n -> {
      if (n < 0x20 || n > 0x7e || n == '\\')
        aSB.append ("\\u{").append (Integer.toHexString (n)).append ('}');
      else
        aSB.appendCodePoint (n);
    });
    return aSB.toString ();
  }

  private void _flush ()
  {
    if (m_aText.length () > 0)
    {
      m_aEvents.add ("T " + esc (m_aText.toString ()));
      m_aText.setLength (0);
    }
  }

  private void _add (@NonNull final String s)
  {
    _flush ();
    m_aEvents.add (s);
  }

  /**
   * The JDK parser reports the end of an internal entity too early when its replacement text has
   * a nested reference: the boundaries of general entities are left out for comparisons with it.
   *
   * @param b
   *        <code>true</code> to ignore them
   * @return this
   */
  @NonNull
  public SaxEventRecorder setIgnoreGeneralEntities (final boolean b)
  {
    m_bIgnoreGeneralEntities = b;
    return this;
  }

  @NonNull
  public List <String> getEvents ()
  {
    _flush ();
    return m_aEvents;
  }

  @Override
  public void startDocument ()
  {
    _add ("startDocument");
  }

  @Override
  public void endDocument ()
  {
    _add ("endDocument");
  }

  @Override
  public void startPrefixMapping (final String sPrefix, final String sURI)
  {
    _add ("N " + sPrefix + "=" + sURI);
  }

  @Override
  public void endPrefixMapping (final String sPrefix)
  {
    _add ("/N " + sPrefix);
  }

  @Override
  public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
  {
    final TreeMap <String, String> aSorted = new TreeMap <> ();
    for (int i = 0; i < aAttrs.getLength (); i++)
      aSorted.put ("{" + aAttrs.getURI (i) + "}" + aAttrs.getLocalName (i) + "|" + aAttrs.getQName (i),
                   esc (aAttrs.getValue (i)) + "|" + aAttrs.getType (i));
    _add ("S {" + sURI + "}" + sLocalName + "|" + esc (sQName) + " " + aSorted);
  }

  @Override
  public void endElement (final String sURI, final String sLocalName, final String sQName)
  {
    _add ("E {" + sURI + "}" + sLocalName + "|" + esc (sQName));
  }

  @Override
  public void characters (final char [] aCh, final int nStart, final int nLength)
  {
    m_aText.append (aCh, nStart, nLength);
  }

  @Override
  public void ignorableWhitespace (final char [] aCh, final int nStart, final int nLength)
  {
    m_aText.append (aCh, nStart, nLength);
  }

  @Override
  public void processingInstruction (final String sTarget, final String sData)
  {
    // The JDK parser does not report PIs in the DTD (SAX says it should): they are left out here
    if (!m_bInDTD)
      _add ("P " + esc (sTarget) + " " + esc (sData));
  }

  @Override
  public void skippedEntity (final String sName)
  {
    _add ("skipped " + sName);
  }

  @Override
  public void comment (final char [] aCh, final int nStart, final int nLength)
  {
    _add ("C " + esc (new String (aCh, nStart, nLength)));
  }

  @Override
  public void startCDATA ()
  {
    _add ("[CDATA");
  }

  @Override
  public void endCDATA ()
  {
    _add ("]CDATA");
  }

  @Override
  public void startDTD (final String sName, final String sPublicId, final String sSystemId)
  {
    _add ("DTD " + sName + " " + sPublicId + " " + sSystemId);
    m_bInDTD = true;
  }

  @Override
  public void endDTD ()
  {
    _add ("/DTD");
    m_bInDTD = false;
  }

  @Override
  public void startEntity (final String sName)
  {
    if (!m_bIgnoreGeneralEntities || sName.startsWith ("%") || sName.startsWith ("["))
      _add ("[E " + sName);
  }

  @Override
  public void endEntity (final String sName)
  {
    if (!m_bIgnoreGeneralEntities || sName.startsWith ("%") || sName.startsWith ("["))
      _add ("]E " + sName);
  }

  @Override
  public void elementDecl (final String sName, final String sModel)
  {
    if (m_bWithDecls)
      _add ("!ELEMENT " + sName + " " + sModel);
  }

  @Override
  public void attributeDecl (final String sEName, final String sAName, final String sType, final String sMode, final String sValue)
  {
    if (m_bWithDecls)
      _add ("!ATTLIST " + sEName + " " + sAName + " " + sType + " " + sMode + " " + esc (sValue));
  }

  @Override
  public void internalEntityDecl (final String sName, final String sValue)
  {
    if (m_bWithDecls)
      _add ("!ENTITY " + sName + " " + esc (sValue));
  }

  @Override
  public void notationDecl (final String sName, final String sPublicId, final String sSystemId)
  {
    if (m_bWithDecls)
      _add ("!NOTATION " + sName + " " + sPublicId + " " + sSystemId);
  }

  /**
   * Asserts that two event lists are equal and shows the first difference with some context.
   *
   * @param sContext
   *        The document
   * @param aExpected
   *        Expected events
   * @param aActual
   *        Actual events
   */
  public static void assertSameEvents (@NonNull final String sContext,
                                       @NonNull final List <String> aExpected,
                                       @NonNull final List <String> aActual)
  {
    final int nMax = Math.max (aExpected.size (), aActual.size ());
    for (int i = 0; i < nMax; i++)
    {
      final String sExp = i < aExpected.size () ? aExpected.get (i) : "<none>";
      final String sAct = i < aActual.size () ? aActual.get (i) : "<none>";
      if (!sExp.equals (sAct))
      {
        final StringBuilder aSB = new StringBuilder ("Events differ at index " + i + "\nDocument: " + esc (sContext));
        for (int j = Math.max (0, i - 3); j < i; j++)
          aSB.append ("\n  same:     ").append (aExpected.get (j));
        aSB.append ("\n  expected: ").append (sExp).append ("\n  actual:   ").append (sAct);
        throw new AssertionError (aSB.toString ());
      }
    }
  }

  /** The result of one parse: the events, or the fatal error */
  public record Result (@Nullable List <String> events, @Nullable String error)
  {
    public boolean isSuccess ()
    {
      return error == null;
    }
  }

  @NonNull
  private static Result _run (@NonNull final XMLReader aReader,
                              @NonNull final InputSource aSrc,
                              final boolean bWithDecls) throws IOException
  {
    final SaxEventRecorder aRec = new SaxEventRecorder (bWithDecls).setIgnoreGeneralEntities (true);
    try
    {
      aReader.setContentHandler (aRec);
      aReader.setErrorHandler (aRec);
      aReader.setProperty ("http://xml.org/sax/properties/lexical-handler", aRec);
      aReader.setProperty ("http://xml.org/sax/properties/declaration-handler", aRec);
      aReader.parse (aSrc);
      return new Result (aRec.getEvents (), null);
    }
    catch (final SAXParseException ex)
    {
      return new Result (null, ex.getMessage ());
    }
    catch (final SAXException ex)
    {
      throw new IllegalStateException (ex);
    }
  }

  @Override
  public void fatalError (final SAXParseException ex) throws SAXException
  {
    throw ex;
  }

  @NonNull
  public static InputSource source (@Nullable final Reader aReader, @Nullable final InputStream aIS)
  {
    final InputSource ret = new InputSource ();
    ret.setCharacterStream (aReader);
    ret.setByteStream (aIS);
    return ret;
  }

  /**
   * Parses with ph-xml-parser.
   *
   * @param aSrc
   *        Input
   * @param bNamespaces
   *        namespace aware
   * @param eFlavour
   *        flavour
   * @param nBufferSize
   *        char buffer size, &le; 0 for the default
   * @param bWithDecls
   *        record declaration events
   * @return the result
   * @throws IOException
   *         on IO error
   */
  @NonNull
  public static Result parsePhXml (@NonNull final InputSource aSrc,
                                   final boolean bNamespaces,
                                   @NonNull final EParserFlavour eFlavour,
                                   final int nBufferSize,
                                   final boolean bWithDecls) throws IOException
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader (eFlavour);
    aReader.getSettings ().setNamespaceAware (bNamespaces).setCharBufferSize (nBufferSize);
    return _run (aReader, aSrc, bWithDecls);
  }

  /**
   * Parses with the JDK's built-in parser.
   *
   * @param aSrc
   *        Input
   * @param bNamespaces
   *        namespace aware
   * @param bWithDecls
   *        record declaration events
   * @return the result
   * @throws Exception
   *         on configuration error
   */
  @NonNull
  public static Result parseJdk (@NonNull final InputSource aSrc,
                                 final boolean bNamespaces,
                                 final boolean bWithDecls) throws Exception
  {
    final SAXParserFactory aSPF = SAXParserFactory.newDefaultInstance ();
    aSPF.setNamespaceAware (bNamespaces);
    final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
    if (!bNamespaces)
      aReader.setFeature ("http://xml.org/sax/features/namespace-prefixes", true);
    return _run (aReader, aSrc, bWithDecls);
  }
}
