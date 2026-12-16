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
import org.w3c.dom.Node;
import org.w3c.dom.ProcessingInstruction;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * A processing instruction of the compact DOM.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class CompactProcessingInstruction extends AbstractCompactTreeNode implements ProcessingInstruction
{
  CompactProcessingInstruction (@NonNull final CompactDocument aDoc, final int nIndex)
  {
    super (aDoc, nIndex);
  }

  public String getNodeName ()
  {
    return getTarget ();
  }

  public short getNodeType ()
  {
    return PROCESSING_INSTRUCTION_NODE;
  }

  @Override
  public String getNodeValue () throws DOMException
  {
    return getData ();
  }

  @Override
  public String getTextContent () throws DOMException
  {
    return getData ();
  }

  @Override
  public boolean hasChildNodes ()
  {
    return false;
  }

  public String getTarget ()
  {
    return m_aDoc.getNameEntry (m_aDoc.m_aBeta[m_nIndex]).m_sQName;
  }

  public String getData ()
  {
    // alpha is the start in the character store, beta the target name: the length is in the side
    // table of the document
    return m_aDoc.getString (m_aDoc.m_aAlpha[m_nIndex], m_aDoc.getProcessingInstructionLength (m_nIndex));
  }

  public void setData (final String sData) throws DOMException
  {
    throw readOnly ();
  }

  @Override
  public String getBaseURI ()
  {
    // the base URI of the parent (which applies its xml:base), or the document's if detached
    final Node aParent = getParentNode ();
    return aParent != null ? aParent.getBaseURI () : m_aDoc.getDocumentURI ();
  }
}
