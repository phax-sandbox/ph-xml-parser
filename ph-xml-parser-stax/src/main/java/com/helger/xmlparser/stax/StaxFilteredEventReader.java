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

import java.util.NoSuchElementException;

import javax.xml.stream.EventFilter;
import javax.xml.stream.XMLEventReader;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.events.Characters;
import javax.xml.stream.events.XMLEvent;
import javax.xml.stream.util.EventReaderDelegate;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * An event reader that only returns the events an {@link EventFilter} accepts.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class StaxFilteredEventReader extends EventReaderDelegate
{
  private final EventFilter m_aFilter;
  private XMLStreamException m_aPendingException;

  StaxFilteredEventReader (@NonNull final XMLEventReader aReader, @NonNull final EventFilter aFilter)
  {
    super (aReader);
    m_aFilter = aFilter;
  }

  @Override
  @Nullable
  public XMLEvent peek () throws XMLStreamException
  {
    if (m_aPendingException != null)
      throw m_aPendingException;

    final XMLEventReader aReader = getParent ();
    while (true)
    {
      final XMLEvent aEvent = aReader.peek ();
      if (aEvent == null || m_aFilter.accept (aEvent))
        return aEvent;
      // not accepted: drop it
      aReader.nextEvent ();
    }
  }

  @Override
  public boolean hasNext ()
  {
    try
    {
      return peek () != null;
    }
    catch (final XMLStreamException ex)
    {
      // Preserve the parse error: peeking may already have exhausted the underlying reader.
      m_aPendingException = ex;
      return true;
    }
  }

  @Override
  @NonNull
  public XMLEvent nextEvent () throws XMLStreamException
  {
    if (m_aPendingException != null)
    {
      final XMLStreamException ex = m_aPendingException;
      m_aPendingException = null;
      throw ex;
    }
    if (peek () == null)
      throw new NoSuchElementException ("There is no further accepted event");
    return getParent ().nextEvent ();
  }

  @Override
  @NonNull
  public Object next ()
  {
    try
    {
      return nextEvent ();
    }
    catch (final XMLStreamException ex)
    {
      final NoSuchElementException ret = new NoSuchElementException (ex.getMessage ());
      ret.initCause (ex);
      throw ret;
    }
  }

  @Override
  @NonNull
  public XMLEvent nextTag () throws XMLStreamException
  {
    // through the filter, not the underlying reader's nextTag
    while (true)
    {
      final XMLEvent aEvent = nextEvent ();
      if (aEvent.isStartElement () || aEvent.isEndElement ())
        return aEvent;
      final int nType = aEvent.getEventType ();
      final boolean bSkip = nType == XMLStreamConstants.COMMENT ||
                            nType == XMLStreamConstants.PROCESSING_INSTRUCTION ||
                            nType == XMLStreamConstants.SPACE ||
                            nType == XMLStreamConstants.START_DOCUMENT ||
                            (aEvent.isCharacters () && ((Characters) aEvent).isWhiteSpace ());
      if (!bSkip)
        throw new XMLStreamException ("Found " +
                                      PhXmlXMLStreamReader.getEventTypeName (nType) +
                                      ", expected START_ELEMENT or END_ELEMENT",
                                      aEvent.getLocation ());
    }
  }

  @Override
  public void setParent (final XMLEventReader aReader)
  {
    m_aPendingException = null;
    super.setParent (aReader);
  }

  @Override
  public void close () throws XMLStreamException
  {
    m_aPendingException = null;
    super.close ();
  }
}
