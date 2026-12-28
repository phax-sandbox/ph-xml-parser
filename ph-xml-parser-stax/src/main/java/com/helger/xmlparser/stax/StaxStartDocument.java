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

import javax.xml.stream.Location;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.events.StartDocument;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.WillNotClose;
import com.helger.annotation.concurrent.Immutable;

/**
 * The start document event, which tells exactly what the XML declaration contained (the start
 * documents of the JDK's {@link javax.xml.stream.XMLEventFactory} cannot leave the encoding unset
 * while setting the standalone declaration).
 *
 * @author Philip Helger
 */
@Immutable
final class StaxStartDocument extends AbstractStaxEvent implements StartDocument
{
  private final String m_sSystemID;
  private final String m_sEncoding;
  private final String m_sVersion;
  private final boolean m_bStandalone;
  private final boolean m_bStandaloneSet;

  StaxStartDocument (@Nullable final String sSystemID,
                     @Nullable final String sEncoding,
                     @Nullable final String sVersion,
                     final boolean bStandalone,
                     final boolean bStandaloneSet,
                     @Nullable final Location aLocation)
  {
    super (aLocation);
    m_sSystemID = sSystemID;
    m_sEncoding = sEncoding;
    m_sVersion = sVersion;
    m_bStandalone = bStandalone;
    m_bStandaloneSet = bStandaloneSet;
  }

  public int getEventType ()
  {
    return XMLStreamConstants.START_DOCUMENT;
  }

  @Nullable
  public String getSystemId ()
  {
    return m_sSystemID;
  }

  @NonNull
  public String getCharacterEncodingScheme ()
  {
    // the default of the XML specification if the declaration has no encoding
    return m_sEncoding != null ? m_sEncoding : "UTF-8";
  }

  public boolean encodingSet ()
  {
    return m_sEncoding != null;
  }

  public boolean isStandalone ()
  {
    return m_bStandalone;
  }

  public boolean standaloneSet ()
  {
    return m_bStandaloneSet;
  }

  @Nullable
  public String getVersion ()
  {
    // as XMLStreamReader.getVersion () and the JDK: null without an XML declaration
    return m_sVersion;
  }

  @Override
  protected void writeTo (@NonNull @WillNotClose final Writer aWriter) throws IOException
  {
    aWriter.write ("<?xml version=\"" + (m_sVersion != null ? m_sVersion : "1.0") + "\"");
    if (m_sEncoding != null)
      aWriter.write (" encoding=\"" + m_sEncoding + "\"");
    if (m_bStandaloneSet)
      aWriter.write (" standalone=\"" + (m_bStandalone ? "yes" : "no") + "\"");
    aWriter.write ("?>");
  }
}
