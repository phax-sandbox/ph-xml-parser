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
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.xml.namespace.NamespaceContext;
import javax.xml.namespace.QName;
import javax.xml.stream.Location;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.events.Attribute;
import javax.xml.stream.events.Namespace;
import javax.xml.stream.events.StartElement;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.WillNotClose;
import com.helger.annotation.concurrent.Immutable;

/**
 * A start element event. Its getters answer as those of the JDK's
 * {@link javax.xml.stream.XMLEventFactory}; unlike those it writes the start tag as XML (the JDK
 * writes the namespace URI of the element name in brackets before the name), with its namespace
 * declarations and the attributes that were specified (not those defaulted from the DTD).
 *
 * @author Philip Helger
 * @since 0.9.1
 */
@Immutable
final class StaxStartElement extends AbstractStaxEvent implements StartElement
{
  private final QName m_aName;
  private final Map <QName, StaxAttribute> m_aAttributes;
  private final List <StaxNamespace> m_aNamespaces;
  private final NamespaceContext m_aNamespaceContext;

  StaxStartElement (@NonNull final QName aName,
                    @NonNull final List <StaxAttribute> aAttributes,
                    @NonNull final List <StaxNamespace> aNamespaces,
                    @Nullable final NamespaceContext aNamespaceContext,
                    @Nullable final Location aLocation)
  {
    super (aLocation);
    m_aName = aName;
    m_aAttributes = new LinkedHashMap <> ();
    for (final StaxAttribute aAttr : aAttributes)
      m_aAttributes.put (aAttr.getName (), aAttr);
    m_aNamespaces = List.copyOf (aNamespaces);
    m_aNamespaceContext = aNamespaceContext;
  }

  public int getEventType ()
  {
    return XMLStreamConstants.START_ELEMENT;
  }

  @NonNull
  public QName getName ()
  {
    return m_aName;
  }

  @NonNull
  public Iterator <Attribute> getAttributes ()
  {
    return List.<Attribute> copyOf (m_aAttributes.values ()).iterator ();
  }

  @NonNull
  public Iterator <Namespace> getNamespaces ()
  {
    return List.<Namespace> copyOf (m_aNamespaces).iterator ();
  }

  @Nullable
  public Attribute getAttributeByName (@Nullable final QName aName)
  {
    return aName == null ? null : m_aAttributes.get (aName);
  }

  @Nullable
  public NamespaceContext getNamespaceContext ()
  {
    return m_aNamespaceContext;
  }

  @Nullable
  public String getNamespaceURI (final String sPrefix)
  {
    // as the JDK: the namespace of the element name for its prefix, else the namespace context
    if (m_aName.getPrefix ().equals (sPrefix))
      return m_aName.getNamespaceURI ();
    return m_aNamespaceContext == null ? null : m_aNamespaceContext.getNamespaceURI (sPrefix);
  }

  @Override
  protected void writeTo (@NonNull @WillNotClose final Writer aWriter) throws IOException
  {
    aWriter.write ('<');
    final String sPrefix = m_aName.getPrefix ();
    if (!sPrefix.isEmpty ())
      aWriter.write (sPrefix + ":");
    aWriter.write (m_aName.getLocalPart ());

    for (final StaxNamespace aNamespace : m_aNamespaces)
    {
      aWriter.write (' ');
      aNamespace.writeTo (aWriter);
    }

    for (final StaxAttribute aAttr : m_aAttributes.values ())
    {
      // an attribute defaulted from the DTD is not written: the DTD supplies it again
      if (aAttr.isSpecified ())
      {
        aWriter.write (' ');
        aAttr.writeTo (aWriter);
      }
    }
    aWriter.write ('>');
  }
}
