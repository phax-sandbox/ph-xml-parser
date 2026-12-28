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

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.Attributes;
import org.xml.sax.EntityResolver;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of the use of {@link org.xml.sax.ext.EntityResolver2} and {@link EntityResolver} by
 * {@link PhXmlXMLReader}.
 *
 * @author Philip Helger
 */
public final class EntityResolver2Test
{
  private static final String DOC_URI = "http://example.org/dir/doc.xml";
  private static final String DOC = "<!DOCTYPE a PUBLIC '-//X//DTD' 'dtd/ext.dtd' [<!ENTITY e SYSTEM 'e.xml'><!ENTITY % p SYSTEM 'p.ent'>%p;]><a>&e;&f;&g;</a>";

  /** Records resolver calls and the resulting document */
  private static class Recorder extends DefaultHandler2
  {
    protected final List <String> m_aCalls = new ArrayList <> ();
    protected final StringBuilder m_aOut = new StringBuilder ();

    @NonNull
    private static InputSource _content (@NonNull final String sSystemID)
    {
      final String sContent;
      if (sSystemID.endsWith ("ext.dtd"))
        sContent = "<!ENTITY f SYSTEM 'f.xml'><!ATTLIST a x CDATA 'dtd'>";
      else
        if (sSystemID.endsWith ("p.ent"))
          sContent = "<!ENTITY g 'from-pe'>";
        else
          sContent = sSystemID.substring (sSystemID.lastIndexOf ('/') + 1);
      return new InputSource (new NonBlockingStringReader (sContent));
    }

    @Override
    public InputSource resolveEntity (final String sName, final String sPublicID, final String sBaseURI, final String sSystemID)
    {
      m_aCalls.add (sName + "|" + sPublicID + "|" + sBaseURI + "|" + sSystemID);
      return _content (sSystemID);
    }

    @Override
    public InputSource resolveEntity (final String sPublicID, final String sSystemID)
    {
      m_aCalls.add (sPublicID + "|" + sSystemID);
      return _content (sSystemID);
    }

    @Override
    public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
    {
      m_aOut.append ('<').append (sQName);
      for (int i = 0; i < aAttrs.getLength (); i++)
        m_aOut.append (' ').append (aAttrs.getQName (i)).append ('=').append (aAttrs.getValue (i));
      m_aOut.append ('>');
    }

    @Override
    public void characters (final char [] aCh, final int nStart, final int nLength)
    {
      m_aOut.append (aCh, nStart, nLength);
    }
  }

  /** Additionally provides an external subset */
  private static final class SubsetRecorder extends Recorder
  {
    @Override
    public InputSource getExternalSubset (final String sName, final String sBaseURI)
    {
      m_aCalls.add ("subset|" + sName + "|" + sBaseURI);
      return new InputSource (new NonBlockingStringReader ("<!ATTLIST a d CDATA 'from-subset'>"));
    }
  }

  @NonNull
  private static InputSource _doc (@NonNull final String sXml)
  {
    final InputSource ret = new InputSource (new NonBlockingStringReader (sXml));
    ret.setSystemId (DOC_URI);
    return ret;
  }

  @Test
  public void testResolveEntityWithNameAndBaseURI () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final Recorder aRec = new Recorder ();
    aReader.setEntityResolver (aRec);
    aReader.setContentHandler (aRec);
    aReader.parse (_doc (DOC));
    // the system ID as written, the base URI to resolve it against; an entity declared in the
    // external subset has the subset as base
    assertEquals ("[%p|null|" + DOC_URI + "|p.ent, " +
                  "[dtd]|-//X//DTD|" + DOC_URI + "|dtd/ext.dtd, " +
                  "e|null|" + DOC_URI + "|e.xml, " +
                  "f|null|http://example.org/dir/dtd/ext.dtd|f.xml]",
                  aRec.m_aCalls.toString ());
    assertEquals ("<a x=dtd>e.xmlf.xmlfrom-pe", aRec.m_aOut.toString ());
  }

  @Test
  public void testWithoutEntityResolver2 () throws Exception
  {
    // use-entity-resolver2 switched off: only the SAX1 method, with absolute system IDs
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setFeature ("http://xml.org/sax/features/use-entity-resolver2", false);
    final Recorder aRec = new SubsetRecorder ();
    aReader.setEntityResolver (aRec);
    aReader.setContentHandler (aRec);
    aReader.parse (_doc (DOC));
    assertEquals ("[null|http://example.org/dir/p.ent, " +
                  "-//X//DTD|http://example.org/dir/dtd/ext.dtd, " +
                  "null|http://example.org/dir/e.xml, " +
                  "null|http://example.org/dir/dtd/f.xml]",
                  aRec.m_aCalls.toString ());
    assertEquals ("<a x=dtd>e.xmlf.xmlfrom-pe", aRec.m_aOut.toString ());

    // and no external subset is asked for
    aRec.m_aCalls.clear ();
    aReader.parse (_doc ("<!DOCTYPE a [<!ELEMENT a ANY>]><a/>"));
    assertEquals ("[]", aRec.m_aCalls.toString ());
  }

  @Test
  public void testPlainEntityResolver () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final List <String> aCalls = new ArrayList <> ();
    final EntityResolver aResolver = (sPublicID, sSystemID) -> {
      aCalls.add (sPublicID + "|" + sSystemID);
      return Recorder._content (sSystemID);
    };
    aReader.setEntityResolver (aResolver);
    assertEquals (aResolver, aReader.getEntityResolver ());
    aReader.parse (_doc (DOC));
    assertEquals ("[null|http://example.org/dir/p.ent, " +
                  "-//X//DTD|http://example.org/dir/dtd/ext.dtd, " +
                  "null|http://example.org/dir/e.xml, " +
                  "null|http://example.org/dir/dtd/f.xml]",
                  aCalls.toString ());
  }

  @Test
  public void testResolverReturningNullFallsBackToTheSystemID () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final List <String> aCalls = new ArrayList <> ();
    aReader.setEntityResolver ( (sPublicID, sSystemID) -> {
      aCalls.add (sSystemID);
      return null;
    });
    aReader.setProperty (XMLConstants.ACCESS_EXTERNAL_DTD, "");
    try
    {
      aReader.parse (_doc ("<!DOCTYPE a SYSTEM 'x.dtd'><a/>"));
      fail ();
    }
    catch (final SAXParseException ex)
    {
      // the URL itself may not be accessed
      assertTrue (ex.getMessage (), ex.getMessage ().contains ("accessExternalDTD"));
    }
    assertEquals ("[http://example.org/dir/x.dtd]", aCalls.toString ());
  }

  @Test
  public void testGetExternalSubsetWithDoctype () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final Recorder aRec = new SubsetRecorder ();
    aReader.setEntityResolver (aRec);
    aReader.setContentHandler (aRec);
    // a DOCTYPE without external ID: the resolver may provide the external subset
    aReader.parse (_doc ("<!DOCTYPE a [<!ELEMENT a ANY>]><a/>"));
    assertEquals ("[subset|a|" + DOC_URI + "]", aRec.m_aCalls.toString ());
    assertEquals ("<a d=from-subset>", aRec.m_aOut.toString ());
  }

  @Test
  public void testGetExternalSubsetWithoutDoctype () throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    final Recorder aRec = new SubsetRecorder ();
    aReader.setEntityResolver (aRec);
    aReader.setContentHandler (aRec);
    // EntityResolver2: also invoked when the root element is found without a DOCTYPE
    aReader.parse (_doc ("<a/>"));
    assertEquals ("[subset|a|" + DOC_URI + "]", aRec.m_aCalls.toString ());
    assertEquals ("<a d=from-subset>", aRec.m_aOut.toString ());
  }
}
