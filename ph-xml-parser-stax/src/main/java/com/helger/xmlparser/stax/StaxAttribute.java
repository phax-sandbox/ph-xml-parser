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

import javax.xml.namespace.QName;
import javax.xml.stream.Location;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.events.Attribute;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.WillNotClose;
import com.helger.annotation.concurrent.Immutable;

/**
 * An attribute event with its DTD type and whether it was specified, which the attributes of the
 * JDK's {@link javax.xml.stream.XMLEventFactory} cannot carry.
 *
 * @author Philip Helger
 */
@Immutable
final class StaxAttribute extends AbstractStaxEvent implements Attribute
{
  private final QName m_aName;
  private final String m_sValue;
  private final String m_sDTDType;
  private final boolean m_bSpecified;

  StaxAttribute (@NonNull final QName aName,
                 @NonNull final String sValue,
                 @NonNull final String sDTDType,
                 final boolean bSpecified,
                 @Nullable final Location aLocation)
  {
    super (aLocation);
    m_aName = aName;
    m_sValue = sValue;
    m_sDTDType = sDTDType;
    m_bSpecified = bSpecified;
  }

  public int getEventType ()
  {
    return XMLStreamConstants.ATTRIBUTE;
  }

  @NonNull
  public QName getName ()
  {
    return m_aName;
  }

  @NonNull
  public String getValue ()
  {
    return m_sValue;
  }

  @NonNull
  public String getDTDType ()
  {
    return m_sDTDType;
  }

  public boolean isSpecified ()
  {
    return m_bSpecified;
  }

  @Override
  protected void writeTo (@NonNull @WillNotClose final Writer aWriter) throws IOException
  {
    final String sPrefix = m_aName.getPrefix ();
    if (!sPrefix.isEmpty ())
      aWriter.write (sPrefix + ":");
    aWriter.write (m_aName.getLocalPart () + "=\"");
    writeEscaped (aWriter, m_sValue);
    aWriter.write ('"');
  }
}
