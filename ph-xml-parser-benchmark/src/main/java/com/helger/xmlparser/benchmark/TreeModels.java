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
import java.io.StringReader;
import java.util.ArrayDeque;
import java.util.Deque;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.sax.SAXSource;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.PhXmlDocumentBuilderFactory;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.phoxtrot.xdm.ENodeKind;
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
@NotThreadSafe ("the public array ALL can be modified by callers")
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
     * @param sSystemID
     *        The system ID of the document (for relative references). May be <code>null</code>.
     * @return The tree (the object that keeps it alive)
     * @throws Exception
     *         on parse errors
     */
    @NonNull
    Object build (byte @NonNull [] aBytes, @Nullable String sSystemID) throws Exception;

    /**
     * @param aBytes
     *        The document
     * @return The tree (the object that keeps it alive)
     * @throws Exception
     *         on parse errors
     */
    @NonNull
    default Object build (final byte @NonNull [] aBytes) throws Exception
    {
      return build (aBytes, null);
    }

    /**
     * Reads every node: name, value, attributes.
     *
     * @param aTree
     *        A tree returned by {@link #build(byte[], String)}
     * @param aCounts
     *        The counters to fill (reset first)
     * @return A checksum
     */
    long traverse (@NonNull Object aTree, @NonNull ParseCounts aCounts);

    /**
     * Reads every node: name, value, attributes.
     *
     * @param aTree
     *        A tree returned by {@link #build(byte[], String)}
     * @return A checksum
     */
    default long traverse (@NonNull final Object aTree)
    {
      return traverse (aTree, new ParseCounts ());
    }
  }

  /** All model names */
  public static final String [] ALL = { "jdk", "jdk-nodefer", "xerces", "saxon", "phoxtrot", "ph-xml-parser-fast", "ph-xml-parser-compact" };

  /** Resolves every external entity and DTD to empty content */
  public static final EntityResolver EMPTY_ENTITY_RESOLVER = (sPublicID, sSystemID) -> new InputSource (new StringReader (""));

  /**
   * Fatal errors are thrown without the console output of the JDK's default handler, warnings and
   * validity errors are ignored (the benchmarks do not validate).
   */
  public static final ErrorHandler SILENT_ERROR_HANDLER = new ErrorHandler ()
  {
    public void warning (final SAXParseException ex)
    {}

    public void error (final SAXParseException ex)
    {}

    public void fatalError (final SAXParseException ex) throws SAXException
    {
      throw ex;
    }
  };

  private TreeModels ()
  {}

  @NonNull
  private static InputSource _createInputSource (final byte @NonNull [] aBytes, @Nullable final String sSystemID)
  {
    final InputSource ret = new InputSource (new ByteArrayInputStream (aBytes));
    ret.setSystemId (sSystemID);
    return ret;
  }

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
  private static long _traverseDom (@NonNull final Document aDoc, @NonNull final ParseCounts aCounts)
  {
    long n = 0;
    aCounts.reset ();
    Node aNode = aDoc.getDocumentElement ();
    final Node aRoot = aNode;
    while (aNode != null)
    {
      n += aNode.getNodeName ().length ();
      final short nType = aNode.getNodeType ();
      if (nType == Node.ELEMENT_NODE)
      {
        final NamedNodeMap aAttrs = aNode.getAttributes ();
        final int nAttrs = aAttrs.getLength ();
        for (int i = 0; i < nAttrs; i++)
        {
          final Node aAttr = aAttrs.item (i);
          n += aAttr.getNodeValue ().length ();
          // namespace declarations are no attributes in SAX, StAX and XDM
          if (!XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (aAttr.getNamespaceURI ()))
            aCounts.m_nAttributes++;
        }
        aCounts.m_nElements++;
      }
      else
      {
        final String s = aNode.getNodeValue ();
        if (s != null)
        {
          n += s.length ();
          if (nType == Node.TEXT_NODE || nType == Node.CDATA_SECTION_NODE)
            aCounts.m_nTextChars += s.length ();
        }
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

  private static long _traverseXdm (@NonNull final IXdmNode aRoot, @NonNull final ParseCounts aCounts)
  {
    long n = 0;
    aCounts.reset ();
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
      final ENodeKind eKind = aNode.getKind ();
      if (eKind == ENodeKind.ELEMENT)
      {
        aCounts.m_nElements++;
        aCounts.m_nAttributes += nAttrs;
      }
      final int nChildren = aNode.getChildCount ();
      if (nChildren == 0)
      {
        final String s = aNode.getValue ();
        if (s != null)
        {
          n += s.length ();
          if (eKind == ENodeKind.TEXT)
            aCounts.m_nTextChars += s.length ();
        }
      }
      for (int i = nChildren - 1; i >= 0; i--)
        aStack.push (aNode.getChildAtIndex (i));
    }
    return n;
  }

  private static long _traverseSaxon (@NonNull final NodeInfo aRoot, @NonNull final ParseCounts aCounts)
  {
    long n = 0;
    aCounts.reset ();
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
        {
          n += aAttr.getValue ().length ();
          aCounts.m_nAttributes++;
        }
        aCounts.m_nElements++;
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
        {
          final int nLen = aNode.getStringValue ().length ();
          n += nLen;
          if (nKind == Type.TEXT)
            aCounts.m_nTextChars += nLen;
        }
    }
    return n;
  }

  @NonNull
  private static ITreeModel _createDom (@NonNull final String sModel, final boolean bBlockExternal) throws Exception
  {
    final DocumentBuilderFactory aDBF = _createDomFactory (sModel);
    aDBF.setNamespaceAware (true);
    final DocumentBuilder aBuilder = aDBF.newDocumentBuilder ();
    aBuilder.setErrorHandler (SILENT_ERROR_HANDLER);
    if (bBlockExternal)
      aBuilder.setEntityResolver (EMPTY_ENTITY_RESOLVER);
    return new ITreeModel ()
    {
      public Object build (final byte @NonNull [] aBytes, @Nullable final String sSystemID) throws Exception
      {
        return aBuilder.parse (_createInputSource (aBytes, sSystemID));
      }

      public long traverse (@NonNull final Object aTree, @NonNull final ParseCounts aCounts)
      {
        return _traverseDom ((Document) aTree, aCounts);
      }
    };
  }

  @NonNull
  private static ITreeModel _createSaxon (final boolean bBlockExternal) throws Exception
  {
    // One configuration (and name pool) for all parses, as in an application
    final Configuration aConfig = new Configuration ();
    final SAXParserFactory aSPF = SAXParserFactory.newDefaultInstance ();
    aSPF.setNamespaceAware (true);
    final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
    aReader.setErrorHandler (SILENT_ERROR_HANDLER);
    if (bBlockExternal)
      aReader.setEntityResolver (EMPTY_ENTITY_RESOLVER);
    return new ITreeModel ()
    {
      public Object build (final byte @NonNull [] aBytes, @Nullable final String sSystemID) throws Exception
      {
        return aConfig.buildDocumentTree (new SAXSource (aReader, _createInputSource (aBytes, sSystemID)));
      }

      public long traverse (@NonNull final Object aTree, @NonNull final ParseCounts aCounts)
      {
        return _traverseSaxon (((TreeInfo) aTree).getRootNode (), aCounts);
      }
    };
  }

  @NonNull
  private static ITreeModel _createPhoxtrot (final boolean bBlockExternal)
  {
    return new ITreeModel ()
    {
      public Object build (final byte @NonNull [] aBytes, @Nullable final String sSystemID) throws Exception
      {
        final XdmParser aParser = new XdmParser ().setRecordLocations (false);
        if (bBlockExternal)
          aParser.setEntityResolver (EMPTY_ENTITY_RESOLVER);
        return aParser.parse (_createInputSource (aBytes, sSystemID));
      }

      public long traverse (@NonNull final Object aTree, @NonNull final ParseCounts aCounts)
      {
        return _traverseXdm ((IXdmNode) aTree, aCounts);
      }
    };
  }

  /**
   * @param sModel
   *        One of {@link #ALL}
   * @param bBlockExternal
   *        <code>true</code> to resolve every external entity and DTD to empty content,
   *        <code>false</code> for the default behaviour of the parser
   * @return A new model instance (not thread safe)
   * @throws Exception
   *         if the model cannot be created
   */
  @NonNull
  public static ITreeModel create (@NonNull final String sModel, final boolean bBlockExternal) throws Exception
  {
    return switch (sModel)
    {
      case "saxon" -> _createSaxon (bBlockExternal);
      case "phoxtrot" -> _createPhoxtrot (bBlockExternal);
      default -> _createDom (sModel, bBlockExternal);
    };
  }

  /**
   * @param sModel
   *        One of {@link #ALL}
   * @return A new model instance with the default external entity behaviour of the parser (not
   *         thread safe)
   * @throws Exception
   *         if the model cannot be created
   */
  @NonNull
  public static ITreeModel create (@NonNull final String sModel) throws Exception
  {
    return create (sModel, false);
  }
}
