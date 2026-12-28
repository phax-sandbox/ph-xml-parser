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
import java.util.List;

import javax.xml.stream.Location;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.events.DTD;
import javax.xml.stream.events.EntityDeclaration;
import javax.xml.stream.events.NotationDeclaration;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.WillNotClose;
import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsImmutableObject;

/**
 * The DTD event with the declared entities and notations, which the DTD of the JDK's
 * {@link javax.xml.stream.XMLEventFactory} cannot carry.
 *
 * @author Philip Helger
 */
@Immutable
final class StaxDtd extends AbstractStaxEvent implements DTD
{
  private final String m_sText;
  private final List <EntityDeclaration> m_aEntities;
  private final List <NotationDeclaration> m_aNotations;

  StaxDtd (@NonNull final String sText,
           @Nullable final List <EntityDeclaration> aEntities,
           @Nullable final List <NotationDeclaration> aNotations,
           @Nullable final Location aLocation)
  {
    super (aLocation);
    m_sText = sText;
    m_aEntities = aEntities == null ? null : List.copyOf (aEntities);
    m_aNotations = aNotations == null ? null : List.copyOf (aNotations);
  }

  public int getEventType ()
  {
    return XMLStreamConstants.DTD;
  }

  @NonNull
  public String getDocumentTypeDeclaration ()
  {
    return m_sText;
  }

  @Nullable
  public Object getProcessedDTD ()
  {
    // no implementation specific representation, as with the JDK
    return null;
  }

  @Nullable
  @ReturnsImmutableObject
  public List <NotationDeclaration> getNotations ()
  {
    return m_aNotations;
  }

  @Nullable
  @ReturnsImmutableObject
  public List <EntityDeclaration> getEntities ()
  {
    return m_aEntities;
  }

  @Override
  protected void writeTo (@NonNull @WillNotClose final Writer aWriter) throws IOException
  {
    aWriter.write (m_sText);
  }
}
