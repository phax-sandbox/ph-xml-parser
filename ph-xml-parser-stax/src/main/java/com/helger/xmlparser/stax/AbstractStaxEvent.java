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
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.io.Writer;

import javax.xml.namespace.QName;
import javax.xml.stream.Location;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.events.Characters;
import javax.xml.stream.events.EndElement;
import javax.xml.stream.events.StartElement;
import javax.xml.stream.events.XMLEvent;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.WillNotClose;
import com.helger.annotation.concurrent.Immutable;

/**
 * Base class of the event objects this module creates itself: those the JDK's
 * {@link javax.xml.stream.XMLEventFactory} cannot create with all their information (attributes
 * with their DTD type, the DTD with its declarations, entity and notation declarations) or does not
 * write as XML (start elements, namespaces, character data).
 *
 * @author Philip Helger
 */
@Immutable
abstract class AbstractStaxEvent implements XMLEvent
{
  private final Location m_aLocation;

  protected AbstractStaxEvent (@Nullable final Location aLocation)
  {
    m_aLocation = aLocation;
  }

  /**
   * Writes the event as XML text.
   *
   * @param aWriter
   *        The writer. May not be <code>null</code>.
   * @throws IOException
   *         from the writer
   */
  protected abstract void writeTo (@NonNull @WillNotClose Writer aWriter) throws IOException;

  /**
   * Writes a value with the characters escaped that may not occur as such in a quoted attribute
   * value, or that attribute-value normalisation would change (tab, line feed, carriage return).
   *
   * @param aWriter
   *        The writer. May not be <code>null</code>.
   * @param sValue
   *        The value. May not be <code>null</code>.
   * @throws IOException
   *         from the writer
   */
  protected static void writeEscaped (@NonNull @WillNotClose final Writer aWriter,
                                      @NonNull final String sValue) throws IOException
  {
    for (int i = 0; i < sValue.length (); i++)
    {
      final char c = sValue.charAt (i);
      switch (c)
      {
        case '<' -> aWriter.write ("&lt;");
        case '&' -> aWriter.write ("&amp;");
        case '"' -> aWriter.write ("&quot;");
        // attribute-value normalisation (XML 1.0 section 3.3.3)
        // turns literal white space characters into spaces, character references survive it
        case '\t' -> aWriter.write ("&#9;");
        case '\n' -> aWriter.write ("&#10;");
        case '\r' -> aWriter.write ("&#13;");
        default -> aWriter.write (c);
      }
    }
  }

  /**
   * Writes a system literal (XML 1.0 production [11]): in double quotes, or in single quotes if it
   * contains a double quote (a system literal cannot contain both).
   *
   * @param aWriter
   *        The writer. May not be <code>null</code>.
   * @param sSystemID
   *        The system ID. May be <code>null</code> for an unknown one, written as an empty literal.
   * @throws IOException
   *         from the writer
   */
  protected static void writeSystemLiteral (@NonNull @WillNotClose final Writer aWriter,
                                            @Nullable final String sSystemID) throws IOException
  {
    final String sValue = sSystemID == null ? "" : sSystemID;
    final char cQuote = sValue.indexOf ('"') >= 0 ? '\'' : '"';
    aWriter.write (cQuote);
    aWriter.write (sValue);
    aWriter.write (cQuote);
  }

  @Nullable
  public Location getLocation ()
  {
    return m_aLocation;
  }

  public boolean isStartElement ()
  {
    return getEventType () == XMLStreamConstants.START_ELEMENT;
  }

  public boolean isAttribute ()
  {
    return getEventType () == XMLStreamConstants.ATTRIBUTE;
  }

  public boolean isNamespace ()
  {
    return getEventType () == XMLStreamConstants.NAMESPACE;
  }

  public boolean isEndElement ()
  {
    return getEventType () == XMLStreamConstants.END_ELEMENT;
  }

  public boolean isEntityReference ()
  {
    return getEventType () == XMLStreamConstants.ENTITY_REFERENCE;
  }

  public boolean isProcessingInstruction ()
  {
    return getEventType () == XMLStreamConstants.PROCESSING_INSTRUCTION;
  }

  public boolean isCharacters ()
  {
    return getEventType () == XMLStreamConstants.CHARACTERS;
  }

  public boolean isStartDocument ()
  {
    return getEventType () == XMLStreamConstants.START_DOCUMENT;
  }

  public boolean isEndDocument ()
  {
    return getEventType () == XMLStreamConstants.END_DOCUMENT;
  }

  public StartElement asStartElement ()
  {
    // a ClassCastException for any other event, as with the JDK
    return (StartElement) this;
  }

  public EndElement asEndElement ()
  {
    return (EndElement) this;
  }

  public Characters asCharacters ()
  {
    return (Characters) this;
  }

  @Nullable
  public QName getSchemaType ()
  {
    return null;
  }

  public void writeAsEncodedUnicode (@NonNull @WillNotClose final Writer aWriter) throws XMLStreamException
  {
    try
    {
      writeTo (aWriter);
    }
    catch (final IOException ex)
    {
      throw new XMLStreamException (ex);
    }
  }

  @Override
  public String toString ()
  {
    final StringWriter aWriter = new StringWriter ();
    try
    {
      writeTo (aWriter);
    }
    catch (final IOException ex)
    {
      // cannot happen with an in-memory writer
      throw new UncheckedIOException (ex);
    }
    return aWriter.toString ();
  }
}
