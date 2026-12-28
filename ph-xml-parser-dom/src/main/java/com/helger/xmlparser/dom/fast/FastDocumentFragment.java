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
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * A document fragment of the fast DOM.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class FastDocumentFragment extends AbstractFastParentNode implements DocumentFragment
{
  /**
   * @param aDoc
   *        Owner document. May not be <code>null</code>.
   */
  public FastDocumentFragment (@NonNull final FastDocument aDoc)
  {
    super (aDoc);
  }

  public String getNodeName ()
  {
    return "#document-fragment";
  }

  public short getNodeType ()
  {
    return Node.DOCUMENT_FRAGMENT_NODE;
  }
}
