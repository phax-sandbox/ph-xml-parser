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
package com.helger.xmlparser.parser;

import com.helger.annotation.concurrent.Immutable;

/**
 * The stop tables of the hot loops for XML 1.1 documents. A class of its own, so that the tables
 * are only created when the first XML 1.1 document is parsed.
 * <p>
 * Literal text read from an entity must not contain the restricted characters #x7F-#x84 and
 * #x86-#x9F (XML 1.1 productions [1] and [78]); #x85 never reaches the scanner, as it is a line end
 * and normalised to #xA when read. Replacement text of internal entities may contain every
 * character of production [2], the control characters #x1-#x1F included, as they can only come from
 * character references.
 *
 * @author Philip Helger
 */
@Immutable
final class Xml11Chars
{
  /** {@link XmlChars#TEXT_STOP} plus the restricted characters #x7F-#x9F: literal text */
  static final byte [] TEXT_STOP = XmlChars.TEXT_STOP.clone ();
  /** {@link XmlChars#ATTR_STOP} plus the restricted characters #x7F-#x9F: literal text */
  static final byte [] ATTR_STOP = XmlChars.ATTR_STOP.clone ();
  /**
   * {@link XmlChars#TEXT_STOP} without the control characters #x1-#x1F other than CR and LF:
   * replacement text of internal entities
   */
  static final byte [] TEXT_STOP_REPLACEMENT = XmlChars.TEXT_STOP.clone ();
  /**
   * {@link XmlChars#ATTR_STOP} without the control characters #x1-#x1F other than TAB, CR and LF:
   * replacement text of internal entities
   */
  static final byte [] ATTR_STOP_REPLACEMENT = XmlChars.ATTR_STOP.clone ();

  static
  {
    for (int c = 0x7F; c <= 0x9F; c++)
    {
      TEXT_STOP[c] = 1;
      ATTR_STOP[c] = 1;
    }

    for (int c = 0x1; c < 0x20; c++)
      if (c != '\t' && c != '\n' && c != '\r')
      {
        TEXT_STOP_REPLACEMENT[c] = 0;
        ATTR_STOP_REPLACEMENT[c] = 0;
      }
  }

  private Xml11Chars ()
  {}
}
