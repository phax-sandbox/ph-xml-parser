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
package com.helger.xmlparser.io;

import java.nio.charset.CharacterCodingException;

import org.jspecify.annotations.NonNull;

/**
 * Thrown by the decoding readers of this package when the bytes are not legal in the encoding of
 * the entity. The scanner reports it as a fatal error at the current location.
 *
 * @author Philip Helger
 */
public class XmlEncodingException extends CharacterCodingException
{
  // CharacterCodingException has no constructor with a message
  private final String m_sMessage;

  /**
   * @param sMessage
   *        The error message. May not be <code>null</code>.
   */
  public XmlEncodingException (@NonNull final String sMessage)
  {
    m_sMessage = sMessage;
  }

  @Override
  public String getMessage ()
  {
    return m_sMessage;
  }
}
