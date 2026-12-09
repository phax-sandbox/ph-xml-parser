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
package com.helger.xmlparser.dom.fast;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.CDATASection;
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * A CDATA section of the fast DOM.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class FastCDATASection extends FastText implements CDATASection
{
  /**
   * @param aDoc
   *        Owner document. May not be <code>null</code>.
   * @param sData
   *        Text. May not be <code>null</code>.
   */
  public FastCDATASection (@NonNull final FastDocument aDoc, @NonNull final String sData)
  {
    super (aDoc, sData);
  }

  @Override
  @NonNull
  FastText createSplitNode (@NonNull final String sData)
  {
    return new FastCDATASection (getOwnerFastDocument (), sData);
  }

  @Override
  public String getNodeName ()
  {
    return "#cdata-section";
  }

  @Override
  public short getNodeType ()
  {
    return Node.CDATA_SECTION_NODE;
  }
}
