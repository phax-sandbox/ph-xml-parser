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
package com.helger.xmlparser.dom.compact;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.DOMException;
import org.w3c.dom.Text;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.DomAlgorithms;

/**
 * A text node of the compact DOM.
 *
 * @author Philip Helger
 */
@NotThreadSafe
class CompactText extends AbstractCompactCharacterData implements Text
{
  private final boolean m_bElementContentWhitespace;

  CompactText (@NonNull final CompactDocument aDoc, final int nIndex, final boolean bElementContentWhitespace)
  {
    super (aDoc, nIndex);
    m_bElementContentWhitespace = bElementContentWhitespace;
  }

  public String getNodeName ()
  {
    return "#text";
  }

  public short getNodeType ()
  {
    return TEXT_NODE;
  }

  public final Text splitText (final int nOffset) throws DOMException
  {
    throw readOnly ();
  }

  public final boolean isElementContentWhitespace ()
  {
    return m_bElementContentWhitespace;
  }

  public final String getWholeText ()
  {
    return DomAlgorithms.getWholeText (this);
  }

  public final Text replaceWholeText (final String sContent) throws DOMException
  {
    throw readOnly ();
  }
}
