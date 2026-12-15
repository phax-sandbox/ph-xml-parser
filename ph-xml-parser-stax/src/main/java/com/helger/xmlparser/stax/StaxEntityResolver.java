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
package com.helger.xmlparser.stax;

import java.io.InputStream;
import java.io.Reader;
import java.net.URL;

import javax.xml.stream.XMLResolver;
import javax.xml.stream.XMLStreamException;
import javax.xml.transform.stream.StreamSource;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.ext.EntityResolver2;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.parser.UriHelper;

/**
 * Adapts a StAX {@link XMLResolver} to the {@link EntityResolver2} of the scanner. The resolver gets
 * the public ID, the system ID as written, the base URI and no namespace, as with the JDK.
 * <p>
 * Results: an {@link InputStream} (as with the JDK), a {@link Reader}, a {@link StreamSource} or a
 * {@link URL}; <code>null</code> or any other object means the default resolution (as the JDK does
 * for anything but an InputStream). An {@link XMLStreamException} of the resolver is carried
 * through the scanner and thrown unchanged by the stream reader.
 *
 * @author Philip Helger
 */
@Immutable
final class StaxEntityResolver implements EntityResolver2
{
  private final XMLResolver m_aResolver;

  StaxEntityResolver (@NonNull final XMLResolver aResolver)
  {
    m_aResolver = aResolver;
  }

  @Nullable
  private static InputSource _toInputSource (@Nullable final Object aResult,
                                             @Nullable final String sPublicID,
                                             @NonNull final String sAbsoluteSystemID)
  {
    final InputSource ret;
    if (aResult instanceof final InputStream aIS)
      ret = new InputSource (aIS);
    else
      if (aResult instanceof final Reader aReader)
        ret = new InputSource (aReader);
      else
        if (aResult instanceof final URL aURL)
          ret = new InputSource (aURL.toExternalForm ());
        else
          if (aResult instanceof final StreamSource aSS)
          {
            ret = new InputSource (aSS.getSystemId ());
            ret.setByteStream (aSS.getInputStream ());
            ret.setCharacterStream (aSS.getReader ());
            ret.setPublicId (aSS.getPublicId ());
            if (ret.getByteStream () == null && ret.getCharacterStream () == null && ret.getSystemId () == null)
            {
              // an empty source supplies nothing: like an empty InputSource, an error, never the
              // default resolution behind the resolver's back
              return ret;
            }
          }
          else
            return null;
    // the system ID makes relative references in the resolved entity work
    if (ret.getSystemId () == null)
      ret.setSystemId (sAbsoluteSystemID);
    if (ret.getPublicId () == null)
      ret.setPublicId (sPublicID);
    return ret;
  }

  @Nullable
  public InputSource resolveEntity (final String sName,
                                    final String sPublicID,
                                    final String sBaseURI,
                                    final String sSystemID) throws SAXException
  {
    final Object aResult;
    try
    {
      aResult = m_aResolver.resolveEntity (sPublicID, sSystemID, sBaseURI, null);
    }
    catch (final XMLStreamException ex)
    {
      throw new StaxWrappedException (ex);
    }
    return _toInputSource (aResult, sPublicID, UriHelper.resolve (sSystemID, sBaseURI));
  }

  @Nullable
  public InputSource resolveEntity (final String sPublicID, final String sSystemID) throws SAXException
  {
    return resolveEntity (null, sPublicID, null, sSystemID);
  }

  @Nullable
  public InputSource getExternalSubset (final String sName, final String sBaseURI)
  {
    // StAX has no equivalent
    return null;
  }
}
