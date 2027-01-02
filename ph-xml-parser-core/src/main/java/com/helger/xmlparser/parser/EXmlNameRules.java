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

/**
 * The rules that decide which characters may start and occur in names (element, attribute, entity,
 * notation and PI target names, name tokens and the names of ID, IDREF and ENTITY values).
 *
 * @author Philip Helger
 */
public enum EXmlNameRules
{
  /**
   * XML 1.0 (Fourth Edition), Appendix B (productions [84] to [89]): the character classes of
   * Unicode 2.0, no supplementary characters. These are the rules the JDK parser applies, so this
   * accepts and rejects exactly the names the JDK parser does.
   */
  FOURTH_EDITION,
  /**
   * XML 1.0 (Fifth Edition), productions [4] and [4a]: broad code point ranges, supplementary
   * characters up to U+EFFFF included. The default.
   */
  FIFTH_EDITION;

  public static final EXmlNameRules DEFAULT = FIFTH_EDITION;

  /**
   * @return <code>true</code> if supplementary characters (U+10000 and above) may occur in names
   */
  public boolean isSupplementaryNameCharAllowed ()
  {
    return this == FIFTH_EDITION;
  }
}
