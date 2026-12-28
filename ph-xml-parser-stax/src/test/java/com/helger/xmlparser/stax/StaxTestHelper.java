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

import java.util.ArrayList;
import java.util.List;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Helpers for the StAX tests: factories of both flavours and a compact textual form of the events.
 *
 * @author Philip Helger
 */
@Immutable
final class StaxTestHelper
{
  private StaxTestHelper ()
  {}

  /**
   * @return New factories of both flavours
   */
  @NonNull
  static List <PhXmlXMLInputFactory> factories ()
  {
    final List <PhXmlXMLInputFactory> ret = new ArrayList <> ();
    for (final EParserFlavour e : EParserFlavour.values ())
      ret.add (new PhXmlXMLInputFactory (e));
    return ret;
  }

  /**
   * @param aReader
   *        The reader on any event
   * @return The current event in a compact textual form
   */
  @NonNull
  static String describe (@NonNull final XMLStreamReader aReader)
  {
    return switch (aReader.getEventType ())
    {
      case XMLStreamConstants.START_DOCUMENT -> "SD";
      case XMLStreamConstants.END_DOCUMENT -> "ED";
      case XMLStreamConstants.START_ELEMENT -> "SE:" + aReader.getName ();
      case XMLStreamConstants.END_ELEMENT -> "EE:" + aReader.getName ();
      case XMLStreamConstants.CHARACTERS -> "C:" + aReader.getText ();
      case XMLStreamConstants.SPACE -> "S:" + aReader.getText ();
      case XMLStreamConstants.CDATA -> "CD:" + aReader.getText ();
      case XMLStreamConstants.COMMENT -> "CO:" + aReader.getText ();
      case XMLStreamConstants.PROCESSING_INSTRUCTION -> "PI:" + aReader.getPITarget () + "|" + aReader.getPIData ();
      case XMLStreamConstants.ENTITY_REFERENCE -> "ER:" + aReader.getLocalName () + "=" + aReader.getText ();
      case XMLStreamConstants.DTD -> "DTD:" + aReader.getText ();
      default -> "?" + aReader.getEventType ();
    };
  }

  /**
   * Reads a whole document.
   *
   * @param aFactory
   *        Factory to use
   * @param sXml
   *        The document
   * @return All events in compact textual form, including START_DOCUMENT and END_DOCUMENT
   * @throws XMLStreamException
   *         on error
   */
  @NonNull
  static List <String> events (@NonNull final XMLInputFactory aFactory,
                               @NonNull final String sXml) throws XMLStreamException
  {
    final XMLStreamReader aReader = aFactory.createXMLStreamReader (new NonBlockingStringReader (sXml));
    final List <String> ret = new ArrayList <> ();
    ret.add (describe (aReader));
    while (aReader.hasNext ())
    {
      aReader.next ();
      ret.add (describe (aReader));
    }
    aReader.close ();
    return ret;
  }

  /**
   * @param aValues
   *        Expected events
   * @return The list
   */
  @NonNull
  static List <String> list (@NonNull final String... aValues)
  {
    return new ArrayList <> (List.of (aValues));
  }
}
