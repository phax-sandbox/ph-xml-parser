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

import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import com.helger.annotation.concurrent.Immutable;

/**
 * The node list of nodes without children.
 *
 * @author Philip Helger
 */
@Immutable
final class FastEmptyNodeList implements NodeList
{
  static final FastEmptyNodeList INSTANCE = new FastEmptyNodeList ();

  private FastEmptyNodeList ()
  {}

  public Node item (final int nIndex)
  {
    return null;
  }

  public int getLength ()
  {
    return 0;
  }
}
