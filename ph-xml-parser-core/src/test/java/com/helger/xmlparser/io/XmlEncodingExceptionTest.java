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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.CharacterCodingException;

import org.junit.Test;

/**
 * Test class for class {@link XmlEncodingException}.
 *
 * @author Philip Helger
 */
public final class XmlEncodingExceptionTest
{
  @Test
  public void testBasic ()
  {
    final XmlEncodingException ex = new XmlEncodingException ("Invalid byte 2 of 3-byte UTF-8 sequence");
    assertEquals ("Invalid byte 2 of 3-byte UTF-8 sequence", ex.getMessage ());
    assertTrue (ex.getLocalizedMessage ().contains ("3-byte"));
    // a CharacterCodingException and therefore an IOException, so readers can throw it from read
    final Object aObj = ex;
    assertTrue (aObj instanceof CharacterCodingException);
  }
}
