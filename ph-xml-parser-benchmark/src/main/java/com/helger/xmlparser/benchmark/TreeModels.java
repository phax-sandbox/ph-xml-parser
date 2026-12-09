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
package com.helger.xmlparser.benchmark;

import java.io.ByteArrayInputStream;
import java.util.ArrayDeque;
import java.util.Deque;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.sax.SAXSource;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

import com.helger.xmlparser.dom.PhXmlDocumentBuilderFactory;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.phoxtrot.xdm.IXdmNode;
import com.helger.phoxtrot.xdm.XdmParser;

import net.sf.saxon.Configuration;
import net.sf.saxon.om.AttributeInfo;
import net.sf.saxon.om.NodeInfo;
import net.sf.saxon.om.TreeInfo;
import net.sf.saxon.type.Type;

/**
 * The in-memory tree models compared by {@link DomParseBenchmark} and {@link DomMemoryMain}: the
 * W3C DOMs of the JDK, Xerces and ph-xml-parser, the Saxon TinyTree and the phoxtrot XDM tree. Saxon and
 * phoxtrot are fed by the JDK's built-in SAX parser.
 *
 * @author Philip Helger
 */
public final class TreeModels
{
  /**
   * Builds and reads one tree model. An instance is reused for many parses on one thread.
   */
  public interface ITreeModel
  {
    /**
     * @param aBytes
     *        The document
     * @return The tree (the object that keeps it alive)
     * @throws Exception
     *         on parse errors
     */
    @NonNull
    Object build (byte @NonNull [] aBytes) throws Exception;

    /**
     * Reads every node: name, value, attributes.
     *
     * @param aTree
     *        A tree returned by {@link #build(byte[])}
     * @return A checksum
     */
    long traverse (@NonNull Object aTree);
  }

  /** All model names */
  public static final String [] ALL = { "jdk", "jdk-nodefer", "xerces", "saxon", "phoxtrot", "ph-xml-parser-fast", "ph-xml-parser-compact" };

  private TreeModels ()
  {}

  @NonNull
  private static DocumentBuilderFactory _createDomFactory (@NonNull final String sModel) throws Exception
  {
    return switch (sModel)
    {
      case "jdk" -> DocumentBuilderFactory.newDefaultInstance ();
      case "jdk-nodefer" ->
      {
        final DocumentBuilderFactory ret = DocumentBuilderFactory.newDefaultInstance ();
        ret.setFeature ("http://apache.org/xml/features/dom/defer-node-expansion", false);
        yield ret;
      }
      case "xerces" -> DocumentBuilderFactory.newInstance ("org.apache.xerces.jaxp.DocumentBuilderFactoryImpl", null);
      case "ph-xml-parser-fast" -> new PhXmlDocumentBuilderFactory (EParserFlavour.FAST);
      case "ph-xml-parser-compact" -> new PhXmlDocumentBuilderFactory (EParserFlavour.COMPACT);
      default -> throw new IllegalArgumentException ("Unknown tree model " + sModel);
    };
  }

  /**
   * Reads every DOM node iteratively via the sibling links.
   *
   * @param aDoc
   *        The document
   * @return A checksum
   */
  private static long _traverseDom (@NonNull final Document aDoc)
  {
    long n = 0;
    Node aNode = aDoc.getDocumentElement ();
    final Node aRoot = aNode;
    while (aNode != null)
    {
      n += aNode.getNodeName ().length ();
      if (aNode.getNodeType () == Node.ELEMENT_NODE)
      {
        final NamedNodeMap aAttrs = aNode.getAttributes ();
        for (int i = 0; i < aAttrs.getLength (); i++)
          n += aAttrs.item (i).getNodeValue ().length ();
      }
      else
      {
        final String s = aNode.getNodeValue ();
        if (s != null)
          n += s.length ();
      }
      Node aNext = aNode.getFirstChild ();
      if (aNext == null)
      {
        while (aNode != aRoot && aNode.getNextSibling () == null)
          aNode = aNode.getParentNode ();
        aNext = aNode == aRoot ? null : aNode.getNextSibling ();
      }
      aNode = aNext;
    }
    return n;
  }

  private static long _traverseXdm (@NonNull final IXdmNode aRoot)
  {
    long n = 0;
    final Deque <IXdmNode> aStack = new ArrayDeque <> ();
    aStack.push (aRoot);
    while (!aStack.isEmpty ())
    {
      final IXdmNode aNode = aStack.pop ();
      if (aNode.getName () != null)
        n += aNode.getName ().getLexicalName ().length ();
      final int nAttrs = aNode.getAttributeCount ();
      for (int i = 0; i < nAttrs; i++)
        n += aNode.getAttributeAtIndex (i).getValue ().length ();
      final int nChildren = aNode.getChildCount ();
      if (nChildren == 0)
      {
        final String s = aNode.getValue ();
        if (s != null)
          n += s.length ();
      }
      for (int i = nChildren - 1; i >= 0; i--)
        aStack.push (aNode.getChildAtIndex (i));
    }
    return n;
  }

  private static long _traverseSaxon (@NonNull final NodeInfo aRoot)
  {
    long n = 0;
    final Deque <NodeInfo> aStack = new ArrayDeque <> ();
    aStack.push (aRoot);
    while (!aStack.isEmpty ())
    {
      final NodeInfo aNode = aStack.pop ();
      final int nKind = aNode.getNodeKind ();
      n += aNode.getDisplayName ().length ();
      if (nKind == Type.ELEMENT)
      {
        for (final AttributeInfo aAttr : aNode.attributes ())
          n += aAttr.getValue ().length ();
        for (final NodeInfo aChild : aNode.children ())
          aStack.push (aChild);
      }
      else
        if (nKind == Type.DOCUMENT)
        {
          for (final NodeInfo aChild : aNode.children ())
            aStack.push (aChild);
        }
        else
          n += aNode.getStringValue ().length ();
    }
    return n;
  }

  @NonNull
  private static ITreeModel _createDom (@NonNull final String sModel) throws Exception
  {
    final DocumentBuilderFactory aDBF = _createDomFactory (sModel);
    aDBF.setNamespaceAware (true);
    final DocumentBuilder aBuilder = aDBF.newDocumentBuilder ();
    return new ITreeModel ()
    {
      public Object build (final byte @NonNull [] aBytes) throws Exception
      {
        return aBuilder.parse (new InputSource (new ByteArrayInputStream (aBytes)));
      }

      public long traverse (@NonNull final Object aTree)
      {
        return _traverseDom ((Document) aTree);
      }
    };
  }

  @NonNull
  private static ITreeModel _createSaxon () throws Exception
  {
    // One configuration (and name pool) for all parses, as in an application
    final Configuration aConfig = new Configuration ();
    final SAXParserFactory aSPF = SAXParserFactory.newDefaultInstance ();
    aSPF.setNamespaceAware (true);
    final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
    return new ITreeModel ()
    {
      public Object build (final byte @NonNull [] aBytes) throws Exception
      {
        return aConfig.buildDocumentTree (new SAXSource (aReader, new InputSource (new ByteArrayInputStream (aBytes))));
      }

      public long traverse (@NonNull final Object aTree)
      {
        return _traverseSaxon (((TreeInfo) aTree).getRootNode ());
      }
    };
  }

  @NonNull
  private static ITreeModel _createPhoxtrot ()
  {
    return new ITreeModel ()
    {
      public Object build (final byte @NonNull [] aBytes) throws Exception
      {
        return new XdmParser ().setRecordLocations (false).parse (new InputSource (new ByteArrayInputStream (aBytes)));
      }

      public long traverse (@NonNull final Object aTree)
      {
        return _traverseXdm ((IXdmNode) aTree);
      }
    };
  }

  /**
   * @param sModel
   *        One of {@link #ALL}
   * @return A new model instance (not thread safe)
   * @throws Exception
   *         if the model cannot be created
   */
  @NonNull
  public static ITreeModel create (@NonNull final String sModel) throws Exception
  {
    return switch (sModel)
    {
      case "saxon" -> _createSaxon ();
      case "phoxtrot" -> _createPhoxtrot ();
      default -> _createDom (sModel);
    };
  }
}
