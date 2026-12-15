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

import javax.xml.stream.XMLStreamException;

import org.jspecify.annotations.NonNull;
import org.xml.sax.SAXException;

/**
 * Carries an {@link XMLStreamException} of the user's {@link javax.xml.stream.XMLResolver} or
 * {@link javax.xml.stream.XMLReporter} through the scanner, which only throws {@link SAXException}s.
 * The stream reader throws the original exception again.
 *
 * @author Philip Helger
 */
final class StaxWrappedException extends SAXException
{
  private final XMLStreamException m_aWrapped;

  StaxWrappedException (@NonNull final XMLStreamException ex)
  {
    super (ex.getMessage (), ex);
    m_aWrapped = ex;
  }

  @NonNull
  XMLStreamException getWrapped ()
  {
    return m_aWrapped;
  }
}
