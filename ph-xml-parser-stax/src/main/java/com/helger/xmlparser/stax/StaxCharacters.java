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
import javax.xml.stream.events.Characters;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.WillNotClose;
import com.helger.annotation.concurrent.Immutable;

/**
 * A character data event: text, ignorable white space or a CDATA section. Its getters answer as
 * those of the JDK's {@link javax.xml.stream.XMLEventFactory} (event type
 * {@link XMLStreamConstants#CHARACTERS} for all three); unlike those it writes a carriage return of
 * text as a character reference, as a literal one would be read as a line feed (XML 1.0 section
 * 2.11), and <code>]]&gt;</code> with an escaped <code>&gt;</code>.
 *
 * @author Philip Helger
 * @since 0.9.1
 */
@Immutable
final class StaxCharacters extends AbstractStaxEvent implements Characters
{
  private final String m_sData;
  private final boolean m_bCData;
  private final boolean m_bIgnorableWhiteSpace;

  StaxCharacters (@NonNull final String sData,
                  final boolean bCData,
                  final boolean bIgnorableWhiteSpace,
                  @Nullable final Location aLocation)
  {
    super (aLocation);
    m_sData = sData;
    m_bCData = bCData;
    m_bIgnorableWhiteSpace = bIgnorableWhiteSpace;
  }

  public int getEventType ()
  {
    // as the JDK, also for CDATA sections and ignorable white space
    return XMLStreamConstants.CHARACTERS;
  }

  @NonNull
  public String getData ()
  {
    return m_sData;
  }

  public boolean isWhiteSpace ()
  {
    // as the JDK: not empty and only XML white space
    if (m_sData.isEmpty ())
      return false;

    for (int i = 0; i < m_sData.length (); i++)
    {
      final char c = m_sData.charAt (i);
      if (c != ' ' && c != '\t' && c != '\n' && c != '\r')
        return false;
    }
    return true;
  }

  public boolean isCData ()
  {
    return m_bCData;
  }

  public boolean isIgnorableWhiteSpace ()
  {
    return m_bIgnorableWhiteSpace;
  }

  @Override
  protected void writeTo (@NonNull @WillNotClose final Writer aWriter) throws IOException
  {
    if (m_bCData)
    {
      // a parsed CDATA section contains neither "]]>" nor a carriage return
      aWriter.write ("<![CDATA[" + m_sData + "]]>");
      return;
    }

    for (int i = 0; i < m_sData.length (); i++)
    {
      final char c = m_sData.charAt (i);
      switch (c)
      {
        case '<' -> aWriter.write ("&lt;");
        case '&' -> aWriter.write ("&amp;");
        // only needed after "]]", written always as the JDK does
        case '>' -> aWriter.write ("&gt;");
        case '\r' -> aWriter.write ("&#13;");
        default -> aWriter.write (c);
      }
    }
  }
}
