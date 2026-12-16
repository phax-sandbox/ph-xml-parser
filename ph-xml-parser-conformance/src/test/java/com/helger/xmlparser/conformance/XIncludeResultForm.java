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
package com.helger.xmlparser.conformance;

import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.Attributes;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * The comparable form of an XInclude result: the element tree of the document element as text,
 * built from SAX events or from a DOM. It is computed the same way for the parse result and for the
 * expected output of the W3C XInclude test suite (parsed with the JDK parser), so that only the
 * infoset matters, not how the expected file was written:
 * <ul>
 * <li>elements and attributes by namespace URI and local name (prefixes and namespace declarations
 * are not compared: the suite's expected files declare namespaces in different places than an
 * implementation must),</li>
 * <li>attributes sorted by URI and local name,</li>
 * <li>character data (text and CDATA sections) with adjacent pieces merged,</li>
 * <li>comments and processing instructions inside the document element; everything outside it
 * (prolog, document type declaration) is not part of the form,</li>
 * <li>values written with the characters <code>&amp;</code>, <code>&lt;</code>, <code>&gt;</code>,
 * <code>"</code>, TAB, LF and CR escaped, so that no difference is hidden.</li>
 * </ul>
 * Further normalisations are applied by the caller and documented there.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class XIncludeResultForm extends DefaultHandler2
{
  private final StringBuilder m_aSB = new StringBuilder ();
  private int m_nDepth;
  private boolean m_bInDTD;

  private void _escape (@NonNull final String s)
  {
    for (int i = 0; i < s.length (); i++)
    {
      final char c = s.charAt (i);
      switch (c)
      {
        case '&' -> m_aSB.append ("&amp;");
        case '<' -> m_aSB.append ("&lt;");
        case '>' -> m_aSB.append ("&gt;");
        case '"' -> m_aSB.append ("&quot;");
        case '\t' -> m_aSB.append ("&#9;");
        case '\n' -> m_aSB.append ("&#10;");
        case '\r' -> m_aSB.append ("&#13;");
        default -> m_aSB.append (c);
      }
    }
  }

  private static String _name (@Nullable final String sURI, @NonNull final String sLocalName)
  {
    return sURI == null || sURI.isEmpty () ? sLocalName : "{" + sURI + "}" + sLocalName;
  }

  private void _startElement (@NonNull final String sName, @NonNull final List <String []> aAttrs)
  {
    aAttrs.sort ( (a, b) -> a[0].compareTo (b[0]));
    m_aSB.append ('<').append (sName);
    for (final String [] aAttr : aAttrs)
    {
      m_aSB.append (' ').append (aAttr[0]).append ("=\"");
      _escape (aAttr[1]);
      m_aSB.append ('"');
    }
    m_aSB.append ('>');
    m_nDepth++;
  }

  private void _endElement (@NonNull final String sName)
  {
    m_nDepth--;
    m_aSB.append ("</").append (sName).append ('>');
  }

  private void _comment (@NonNull final String s)
  {
    if (m_nDepth > 0)
    {
      m_aSB.append ("<!--");
      _escape (s);
      m_aSB.append ("-->");
    }
  }

  private void _pi (@NonNull final String sTarget, @NonNull final String sData)
  {
    if (m_nDepth > 0)
    {
      m_aSB.append ("<?").append (sTarget).append (' ');
      _escape (sData);
      m_aSB.append ("?>");
    }
  }

  private void _walkRecursive (@NonNull final Node aNode)
  {
    switch (aNode.getNodeType ())
    {
      case Node.ELEMENT_NODE:
      {
        final Element aElement = (Element) aNode;
        final List <String []> aAttrs = new ArrayList <> ();
        final NamedNodeMap aMap = aElement.getAttributes ();
        for (int i = 0; i < aMap.getLength (); i++)
        {
          final Attr aAttr = (Attr) aMap.item (i);
          // namespace declarations are not compared
          if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (aAttr.getNamespaceURI ()))
            continue;
          aAttrs.add (new String [] { _name (aAttr.getNamespaceURI (), aAttr.getLocalName ()), aAttr.getValue () });
        }
        final String sName = _name (aElement.getNamespaceURI (), aElement.getLocalName ());
        _startElement (sName, aAttrs);
        for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
          _walkRecursive (aChild);
        _endElement (sName);
        break;
      }
      case Node.TEXT_NODE:
      case Node.CDATA_SECTION_NODE:
        _escape (aNode.getNodeValue ());
        break;
      case Node.COMMENT_NODE:
        _comment (aNode.getNodeValue ());
        break;
      case Node.PROCESSING_INSTRUCTION_NODE:
        _pi (aNode.getNodeName (), aNode.getNodeValue ());
        break;
      case Node.ENTITY_REFERENCE_NODE:
        // the content of an entity reference node is part of the infoset of its parent
        for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
          _walkRecursive (aChild);
        break;
      default:
        break;
    }
  }

  /**
   * Adds the document element of a DOM.
   *
   * @param aDocElement
   *        The document element. May not be <code>null</code>.
   */
  void addDocumentElement (@NonNull final Element aDocElement)
  {
    _walkRecursive (aDocElement);
  }

  @Override
  public void startDTD (final String sName, final String sPublicId, final String sSystemId)
  {
    m_bInDTD = true;
  }

  @Override
  public void endDTD ()
  {
    m_bInDTD = false;
  }

  @Override
  public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
  {
    final List <String []> aList = new ArrayList <> ();
    for (int i = 0; i < aAttrs.getLength (); i++)
      aList.add (new String [] { _name (aAttrs.getURI (i), aAttrs.getLocalName (i)), aAttrs.getValue (i) });
    _startElement (_name (sURI, sLocalName), aList);
  }

  @Override
  public void endElement (final String sURI, final String sLocalName, final String sQName)
  {
    _endElement (_name (sURI, sLocalName));
  }

  @Override
  public void characters (final char [] aCh, final int nStart, final int nLength)
  {
    if (m_nDepth > 0)
      _escape (new String (aCh, nStart, nLength));
  }

  @Override
  public void ignorableWhitespace (final char [] aCh, final int nStart, final int nLength)
  {
    characters (aCh, nStart, nLength);
  }

  @Override
  public void comment (final char [] aCh, final int nStart, final int nLength)
  {
    if (!m_bInDTD)
      _comment (new String (aCh, nStart, nLength));
  }

  @Override
  public void processingInstruction (final String sTarget, final String sData)
  {
    _pi (sTarget, sData);
  }

  /**
   * @return The form built so far
   */
  @NonNull
  String getResult ()
  {
    return m_aSB.toString ();
  }
}
