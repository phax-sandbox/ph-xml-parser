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

import javax.xml.stream.XMLEventReader;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.events.Characters;
import javax.xml.stream.events.EntityReference;
import javax.xml.stream.events.XMLEvent;
import javax.xml.stream.util.XMLEventAllocator;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.UnsupportedOperation;

/**
 * The StAX {@link XMLEventReader} of ph-xml-parser: event objects for the events of a
 * {@link XMLStreamReader}, created by an {@link XMLEventAllocator}. The first event is the current
 * event of the stream reader (START_DOCUMENT for a new one).
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class PhXmlXMLEventReader implements XMLEventReader
{
  private final XMLStreamReader m_aReader;
  private final XMLEventAllocator m_aAllocator;
  // the current event of the stream reader was not yet returned
  private boolean m_bCurrentPending = true;
  private XMLEvent m_aPeeked;
  private XMLEvent m_aLast;

  /**
   * Constructor.
   *
   * @param aReader
   *        The stream reader to read from. May not be <code>null</code>.
   * @param aAllocator
   *        The allocator to create the events. May not be <code>null</code>.
   */
  public PhXmlXMLEventReader (@NonNull final XMLStreamReader aReader, @NonNull final XMLEventAllocator aAllocator)
  {
    m_aReader = aReader;
    m_aAllocator = aAllocator;
  }

  @NonNull
  private XMLEvent _readEvent () throws XMLStreamException
  {
    if (m_bCurrentPending)
      m_bCurrentPending = false;
    else
    {
      if (!m_aReader.hasNext ())
        throw new NoSuchElementException ("There are no more events");
      m_aReader.next ();
    }
    return m_aAllocator.allocate (m_aReader);
  }

  public boolean hasNext ()
  {
    if (m_aPeeked != null || m_bCurrentPending)
      return true;
    try
    {
      return m_aReader.hasNext ();
    }
    catch (final XMLStreamException ex)
    {
      // the error is thrown by the following nextEvent
      return true;
    }
  }

  @NonNull
  public XMLEvent nextEvent () throws XMLStreamException
  {
    final XMLEvent ret;
    if (m_aPeeked != null)
    {
      ret = m_aPeeked;
      m_aPeeked = null;
    }
    else
      ret = _readEvent ();
    m_aLast = ret;
    return ret;
  }

  @Nullable
  public XMLEvent peek () throws XMLStreamException
  {
    if (m_aPeeked == null && hasNext ())
      m_aPeeked = _readEvent ();
    return m_aPeeked;
  }

  @NonNull
  public Object next ()
  {
    try
    {
      return nextEvent ();
    }
    catch (final XMLStreamException ex)
    {
      // as with the JDK: Iterator.next can only throw unchecked exceptions
      final NoSuchElementException ret = new NoSuchElementException (ex.getMessage ());
      ret.initCause (ex);
      throw ret;
    }
  }

  @UnsupportedOperation
  public void remove ()
  {
    throw new UnsupportedOperationException ("Events cannot be removed from an XMLEventReader");
  }

  @NonNull
  public String getElementText () throws XMLStreamException
  {
    if (m_aLast == null)
      throw new XMLStreamException ("The last event must be START_ELEMENT to read the element text");
    if (!m_aLast.isStartElement ())
      throw new XMLStreamException ("The last event must be START_ELEMENT to read the element text",
                                    m_aLast.getLocation ());

    final StringBuilder aSB = new StringBuilder ();
    while (true)
    {
      final XMLEvent aEvent = nextEvent ();
      if (aEvent.isEndElement ())
        return aSB.toString ();

      if (aEvent instanceof final Characters aChars)
        aSB.append (aChars.getData ());
      else
        if (aEvent instanceof final EntityReference aRef)
        {
          final String sText = aRef.getDeclaration () == null ? null : aRef.getDeclaration ().getReplacementText ();
          if (sText != null)
            aSB.append (sText);
        }
        else
          if (aEvent.isStartElement ())
            throw new XMLStreamException ("The element text must not contain an element", aEvent.getLocation ());
          else
            if (aEvent.isEndDocument ())
              throw new XMLStreamException ("Unexpected end of the document when reading the element text",
                                            aEvent.getLocation ());
      // comments and processing instructions are skipped
    }
  }

  @NonNull
  public XMLEvent nextTag () throws XMLStreamException
  {
    while (true)
    {
      final XMLEvent aEvent = nextEvent ();
      if (aEvent.isStartElement () || aEvent.isEndElement ())
        return aEvent;

      final boolean bSkip = switch (aEvent.getEventType ())
      {
        case XMLStreamConstants.COMMENT, XMLStreamConstants.PROCESSING_INSTRUCTION, XMLStreamConstants.SPACE, XMLStreamConstants.START_DOCUMENT -> true;
        case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA -> ((Characters) aEvent).isWhiteSpace ();
        default -> false;
      };

      if (!bSkip)
        throw new XMLStreamException ("Found " +
                                      PhXmlXMLStreamReader.getEventTypeName (aEvent.getEventType ()) +
                                      ", expected START_ELEMENT or END_ELEMENT",
                                      aEvent.getLocation ());
    }
  }

  @Nullable
  public Object getProperty (final String sName)
  {
    return m_aReader.getProperty (sName);
  }

  public void close () throws XMLStreamException
  {
    m_aReader.close ();
  }
}
