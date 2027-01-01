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
package com.helger.xmlparser.sax;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * The JAXP SAXParserFactory of the compact flavour, for use with
 * {@link javax.xml.parsers.SAXParserFactory#newInstance(String, ClassLoader)}.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class PhXmlCompactSAXParserFactory extends PhXmlSAXParserFactory
{
  /**
   * Constructor creating a factory for parsers of the {@link EParserFlavour#COMPACT compact} flavour.
   */
  public PhXmlCompactSAXParserFactory ()
  {
    super (EParserFlavour.COMPACT);
  }
}
