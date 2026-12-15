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

import javax.xml.stream.StreamFilter;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.util.StreamReaderDelegate;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * A stream reader that only stops at the events a {@link StreamFilter} accepts. As with the JDK,
 * it starts at the first accepted event, and {@link #hasNext()} already moves the underlying reader
 * to the next accepted event.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class StaxFilteredStreamReader extends StreamReaderDelegate
{
  private final StreamFilter m_aFilter;
  // hasNext found the next accepted event; the underlying reader stands on it
  private boolean m_bHasLookahead;
  private int m_nLookahead;

  StaxFilteredStreamReader (@NonNull final XMLStreamReader aReader, @NonNull final StreamFilter aFilter) throws XMLStreamException
  {
    super (aReader);
    m_aFilter = aFilter;
    // start at the first accepted event; if there is none, the reader stays at the end
    if (!aFilter.accept (aReader))
      _findNext ();
  }

  /**
   * @return The type of the next accepted event, -1 if there is none
   */
  private int _findNext () throws XMLStreamException
  {
    final XMLStreamReader aReader = getParent ();
    while (aReader.hasNext ())
    {
      final int nEventType = aReader.next ();
      if (m_aFilter.accept (aReader))
        return nEventType;
    }
    return -1;
  }

  @Override
  public int next () throws XMLStreamException
  {
    if (m_bHasLookahead)
    {
      m_bHasLookahead = false;
      return m_nLookahead;
    }
    final int ret = _findNext ();
    if (ret < 0)
      throw new NoSuchElementException ("There is no further accepted event");
    return ret;
  }

  @Override
  public boolean hasNext () throws XMLStreamException
  {
    if (m_bHasLookahead)
      return true;
    final int nNext = _findNext ();
    if (nNext < 0)
      return false;
    m_bHasLookahead = true;
    m_nLookahead = nNext;
    return true;
  }

  @Override
  public int nextTag () throws XMLStreamException
  {
    // through the filter, not the underlying reader's nextTag
    int nEventType = next ();
    while ((nEventType == CHARACTERS && isWhiteSpace ()) ||
           (nEventType == CDATA && isWhiteSpace ()) ||
           nEventType == SPACE ||
           nEventType == PROCESSING_INSTRUCTION ||
           nEventType == COMMENT)
      nEventType = next ();
    if (nEventType != START_ELEMENT && nEventType != END_ELEMENT)
      throw new XMLStreamException ("Found " +
                                    PhXmlXMLStreamReader.getEventTypeName (nEventType) +
                                    ", expected START_ELEMENT or END_ELEMENT",
                                    getLocation ());
    return nEventType;
  }
}
