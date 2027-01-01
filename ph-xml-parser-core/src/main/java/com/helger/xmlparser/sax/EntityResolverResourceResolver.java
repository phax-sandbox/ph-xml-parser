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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.ls.LSInput;
import org.w3c.dom.ls.LSResourceResolver;
import org.xml.sax.EntityResolver;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.ext.EntityResolver2;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.parser.UriHelper;

/**
 * An {@link LSResourceResolver} that resolves the resources a schema validator loads (e.g. the
 * documents of <code>xsi:schemaLocation</code> hints) through the SAX {@link EntityResolver} of the
 * reader, as the JDK parser does.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class EntityResolverResourceResolver implements LSResourceResolver
{
  /**
   * Carries an {@link IOException} or {@link SAXException} of the entity resolver through the
   * validator, as {@link LSResourceResolver} cannot throw checked exceptions.
   * {@link SchemaValidatingXMLReader#parse(InputSource)} throws the cause again.
   */
  static final class ResolverFailureException extends RuntimeException
  {
    ResolverFailureException (@NonNull final Exception aCause)
    {
      super (aCause);
    }
  }

  /**
   * The {@link InputSource} of the entity resolver as {@link LSInput}.
   */
  @NotThreadSafe
  private static final class InputSourceLSInput implements LSInput
  {
    private Reader m_aCharacterStream;
    private InputStream m_aByteStream;
    private String m_sStringData;
    private String m_sSystemID;
    private String m_sPublicID;
    private String m_sBaseURI;
    private String m_sEncoding;
    private boolean m_bCertifiedText;

    InputSourceLSInput (@NonNull final InputSource aSrc, @Nullable final String sBaseURI)
    {
      m_aCharacterStream = aSrc.getCharacterStream ();
      m_aByteStream = aSrc.getByteStream ();
      m_sSystemID = aSrc.getSystemId ();
      m_sPublicID = aSrc.getPublicId ();
      m_sBaseURI = sBaseURI;
      m_sEncoding = aSrc.getEncoding ();
    }

    public Reader getCharacterStream ()
    {
      return m_aCharacterStream;
    }

    public void setCharacterStream (final Reader aCharacterStream)
    {
      m_aCharacterStream = aCharacterStream;
    }

    public InputStream getByteStream ()
    {
      return m_aByteStream;
    }

    public void setByteStream (final InputStream aByteStream)
    {
      m_aByteStream = aByteStream;
    }

    public String getStringData ()
    {
      return m_sStringData;
    }

    public void setStringData (final String sStringData)
    {
      m_sStringData = sStringData;
    }

    public String getSystemId ()
    {
      return m_sSystemID;
    }

    public void setSystemId (final String sSystemID)
    {
      m_sSystemID = sSystemID;
    }

    public String getPublicId ()
    {
      return m_sPublicID;
    }

    public void setPublicId (final String sPublicID)
    {
      m_sPublicID = sPublicID;
    }

    public String getBaseURI ()
    {
      return m_sBaseURI;
    }

    public void setBaseURI (final String sBaseURI)
    {
      m_sBaseURI = sBaseURI;
    }

    public String getEncoding ()
    {
      return m_sEncoding;
    }

    public void setEncoding (final String sEncoding)
    {
      m_sEncoding = sEncoding;
    }

    public boolean getCertifiedText ()
    {
      return m_bCertifiedText;
    }

    public void setCertifiedText (final boolean bCertifiedText)
    {
      m_bCertifiedText = bCertifiedText;
    }
  }

  private final EntityResolver m_aResolver;
  private final boolean m_bUseEntityResolver2;

  /**
   * @param aResolver
   *        The entity resolver of the reader
   * @param bUseEntityResolver2
   *        The value of the SAX feature use-entity-resolver2: if <code>false</code> an
   *        {@link EntityResolver2} is called through the two-argument method only
   */
  EntityResolverResourceResolver (@NonNull final EntityResolver aResolver, final boolean bUseEntityResolver2)
  {
    m_aResolver = aResolver;
    m_bUseEntityResolver2 = bUseEntityResolver2;
  }

  @Nullable
  public LSInput resolveResource (final String sType,
                                  final String sNamespaceURI,
                                  final String sPublicID,
                                  final String sSystemID,
                                  final String sBaseURI)
  {
    // nothing to resolve without a system ID; null lets the validator use its default resolution
    if (sSystemID == null)
      return null;
    try
    {
      final InputSource aSrc;
      // as in AbstractScannerBase.openExternal: EntityResolver2 gets the system ID as written plus
      // the base URI (and no entity name, as a schema document is no entity), the SAX1 resolver the
      // absolute one
      if (m_aResolver instanceof final EntityResolver2 aResolver2 && m_bUseEntityResolver2)
        aSrc = aResolver2.resolveEntity (null, sPublicID, sBaseURI, sSystemID);
      else
        aSrc = m_aResolver.resolveEntity (sPublicID, UriHelper.resolve (sSystemID, sBaseURI));
      if (aSrc == null)
        return null;
      final InputSourceLSInput aInput = new InputSourceLSInput (aSrc, sBaseURI);
      if (aInput.getPublicId () == null)
        aInput.setPublicId (sPublicID);
      // an input source the resolver left empty stays empty, so that the validator loads nothing,
      // as with the JDK parser; the hint is never opened behind the resolver's back
      if (aInput.getSystemId () == null && (aSrc.getByteStream () != null || aSrc.getCharacterStream () != null))
        aInput.setSystemId (UriHelper.resolve (sSystemID, sBaseURI));
      return aInput;
    }
    catch (final IOException | SAXException ex)
    {
      // LSResourceResolver cannot throw checked exceptions; unwrapped again in the parse method
      throw new ResolverFailureException (ex);
    }
  }
}
