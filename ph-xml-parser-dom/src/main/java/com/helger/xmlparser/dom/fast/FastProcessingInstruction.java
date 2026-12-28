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
import org.w3c.dom.Node;
import org.w3c.dom.ProcessingInstruction;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * A processing instruction of the fast DOM.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class FastProcessingInstruction extends AbstractFastNode implements ProcessingInstruction
{
  private final String m_sTarget;
  private String m_sData;

  /**
   * @param aDoc
   *        Owner document. May not be <code>null</code>.
   * @param sTarget
   *        Target. May not be <code>null</code>.
   * @param sData
   *        Data. May not be <code>null</code>.
   */
  public FastProcessingInstruction (@NonNull final FastDocument aDoc,
                                    @NonNull final String sTarget,
                                    @NonNull final String sData)
  {
    super (aDoc);
    m_sTarget = sTarget;
    m_sData = sData;
  }

  public String getNodeName ()
  {
    return m_sTarget;
  }

  public short getNodeType ()
  {
    return Node.PROCESSING_INSTRUCTION_NODE;
  }

  @Override
  public String getNodeValue ()
  {
    return m_sData;
  }

  @Override
  public void setNodeValue (final String sNodeValue)
  {
    setData (sNodeValue);
  }

  @Override
  public String getTextContent ()
  {
    return m_sData;
  }

  @Override
  public void setTextContent (final String sTextContent)
  {
    setData (sTextContent);
  }

  @Override
  public String getBaseURI ()
  {
    final Node aParent = getParentNode ();
    if (aParent != null)
      return aParent.getBaseURI ();
    final FastDocument aDoc = getOwnerFastDocument ();
    return aDoc == null ? null : aDoc.getDocumentURI ();
  }

  public String getTarget ()
  {
    return m_sTarget;
  }

  public String getData ()
  {
    return m_sData;
  }

  public void setData (final String sData)
  {
    checkWritable ();
    m_sData = sData == null ? "" : sData;
    markModified ();
  }
}
