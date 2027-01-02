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

import java.io.IOException;
import java.io.Writer;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;
import javax.xml.stream.Location;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.events.Namespace;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.WillNotClose;
import com.helger.annotation.concurrent.Immutable;

/**
 * A namespace declaration event. Its getters answer as those of the JDK's
 * {@link javax.xml.stream.XMLEventFactory}; unlike those it writes a default namespace declaration
 * as <code>xmlns="..."</code> and escapes the value.
 *
 * @author Philip Helger
 * @since 0.9.1
 */
@Immutable
final class StaxNamespace extends AbstractStaxEvent implements Namespace
{
  private final String m_sPrefix;
  private final String m_sNamespaceURI;

  /**
   * @param sPrefix
   *        The prefix, empty for the default namespace. May not be <code>null</code>.
   * @param sNamespaceURI
   *        The namespace URI, <code>null</code> for the undeclaration of the default namespace
   *        (<code>xmlns=""</code>), as with the JDK.
   * @param aLocation
   *        The location. May be <code>null</code>.
   */
  StaxNamespace (@NonNull final String sPrefix, @Nullable final String sNamespaceURI, @Nullable final Location aLocation)
  {
    super (aLocation);
    m_sPrefix = sPrefix;
    m_sNamespaceURI = sNamespaceURI;
  }

  public int getEventType ()
  {
    return XMLStreamConstants.NAMESPACE;
  }

  @NonNull
  public QName getName ()
  {
    // as the JDK: the prefix is the local part in the xmlns namespace
    return new QName (XMLConstants.XMLNS_ATTRIBUTE_NS_URI, m_sPrefix, XMLConstants.XMLNS_ATTRIBUTE);
  }

  @Nullable
  public String getValue ()
  {
    return m_sNamespaceURI;
  }

  @NonNull
  public String getDTDType ()
  {
    return "CDATA";
  }

  public boolean isSpecified ()
  {
    // as the JDK
    return false;
  }

  @NonNull
  public String getPrefix ()
  {
    return m_sPrefix;
  }

  @Nullable
  public String getNamespaceURI ()
  {
    return m_sNamespaceURI;
  }

  public boolean isDefaultNamespaceDeclaration ()
  {
    return m_sPrefix.isEmpty ();
  }

  @Override
  protected void writeTo (@NonNull @WillNotClose final Writer aWriter) throws IOException
  {
    aWriter.write (m_sPrefix.isEmpty () ? "xmlns=\"" : "xmlns:" + m_sPrefix + "=\"");
    if (m_sNamespaceURI != null)
      writeEscaped (aWriter, m_sNamespaceURI);
    aWriter.write ('"');
  }
}
