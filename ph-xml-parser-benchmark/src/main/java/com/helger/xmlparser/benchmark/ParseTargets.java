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
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

import javax.xml.parsers.SAXParserFactory;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLResolver;

import org.codehaus.plexus.util.xml.pull.MXParser;
import org.codehaus.plexus.util.xml.pull.XmlPullParser;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.CXmlParserVersion;
import com.helger.xmlparser.benchmark.TreeModels.ITreeModel;

/**
 * All parse targets ("api:implementation") the command line tool can run: one list for every API,
 * with the availability on the class path and the library version. The parsers themselves are
 * created by {@link SaxParseBenchmark#createFactory(String)},
 * {@link StaxParseBenchmark#createFactory(String)} and {@link TreeModels#create(String, boolean)};
 * the work per parse is in {@link Workloads} and {@link ITreeModel#traverse(Object, ParseCounts)}.
 * A new parser is added there and here.
 *
 * @author Philip Helger
 */
@Immutable
public final class ParseTargets
{
  /**
   * One parse of a document, reused for many parses on one thread.
   */
  public interface IParseWorker
  {
    /**
     * @param aBytes
     *        The document
     * @param sSystemID
     *        The system ID of the document (for relative references). May be <code>null</code>.
     * @return A checksum
     * @throws Exception
     *         on parse errors
     */
    long parse (byte @NonNull [] aBytes, @Nullable String sSystemID) throws Exception;

    /**
     * @return The counts of the last parse. The object is reused.
     */
    @NonNull
    ParseCounts getCounts ();
  }

  /**
   * One target: an implementation of an API.
   *
   * @param api
   *        The API
   * @param impl
   *        The implementation name, as used by the benchmark factories
   * @param probeClass
   *        A class that must be on the class path, <code>null</code> for the JDK and ph-xml-parser
   * @param mavenCoordinates
   *        "groupId:artifactId" of the library, <code>null</code> for the JDK and ph-xml-parser
   * @param note
   *        A short remark shown in the list of targets. May be <code>null</code>.
   */
  @Immutable
  public record ParseTarget (@NonNull EParseApi api,
                             @NonNull String impl,
                             @Nullable String probeClass,
                             @Nullable String mavenCoordinates,
                             @Nullable String note)
  {
    @NonNull
    public String getID ()
    {
      return api.getID () + ":" + impl;
    }

    public boolean isAvailable ()
    {
      if (probeClass == null)
        return true;
      try
      {
        Class.forName (probeClass, false, ParseTargets.class.getClassLoader ());
        return true;
      }
      catch (final ClassNotFoundException | LinkageError ex)
      {
        return false;
      }
    }

    @NonNull
    public String getLibraryVersion ()
    {
      if (impl.startsWith ("jdk"))
        return "JDK " + Runtime.version ();
      if (impl.startsWith ("ph-xml-parser"))
        return CXmlParserVersion.BUILD_VERSION;
      return getMavenVersion (mavenCoordinates, probeClass);
    }

    /**
     * @param bBlockExternal
     *        <code>true</code> to resolve every external entity and DTD to empty content,
     *        <code>false</code> for the default behaviour of the parser
     * @return A new worker (not thread safe)
     * @throws Exception
     *         if the parser cannot be created
     */
    @NonNull
    public IParseWorker createWorker (final boolean bBlockExternal) throws Exception
    {
      return switch (api)
      {
        case SAX -> impl.equals ("mxparser") ? _createPullWorker () : _createSaxWorker (impl, bBlockExternal);
        case STAX -> _createStaxWorker (impl, bBlockExternal);
        case DOM -> _createTreeWorker (impl, bBlockExternal);
      };
    }
  }

  private static final String UNKNOWN_VERSION = "unknown";
  /** Filled by the Maven build with the versions of the dependencies */
  private static final String LIBRARY_VERSIONS_FILE = "ph-xml-parser-bench-libraries.properties";
  private static final Properties LIBRARY_VERSIONS = new Properties ();

  private static final List <ParseTarget> ALL;

  static
  {
    final List <ParseTarget> a = new ArrayList <> ();
    a.add (new ParseTarget (EParseApi.SAX, "jdk", null, null, null));
    a.add (new ParseTarget (EParseApi.SAX, "xerces", "org.apache.xerces.jaxp.SAXParserFactoryImpl", "xerces:xercesImpl", null));
    a.add (new ParseTarget (EParseApi.SAX,
                            "woodstox",
                            "com.ctc.wstx.sax.WstxSAXParserFactory",
                            "com.fasterxml.woodstox:woodstox-core",
                            null));
    a.add (new ParseTarget (EParseApi.SAX, "aalto", "com.fasterxml.aalto.sax.SAXParserFactoryImpl", "com.fasterxml:aalto-xml", null));
    a.add (new ParseTarget (EParseApi.SAX, "celerxml", "com.celerxml.SAXParserFactoryImpl", "com.celersms:celerxml", null));
    a.add (new ParseTarget (EParseApi.SAX,
                            "bfo",
                            "com.bfo.sax.BFOSAXParserFactory",
                            "com.bfo:bfo-sax",
                            "parses in a second thread; needs the Maven profile bfo"));
    a.add (new ParseTarget (EParseApi.SAX,
                            "bfo-single",
                            "com.bfo.sax.BFOSAXParserFactory",
                            "com.bfo:bfo-sax",
                            "single threaded; needs the Maven profile bfo"));
    a.add (new ParseTarget (EParseApi.SAX,
                            "mxparser",
                            "org.codehaus.plexus.util.xml.pull.MXParser",
                            "org.codehaus.plexus:plexus-xml",
                            "XmlPull loop doing the work of the SAX handler; no DTD processing"));
    a.add (new ParseTarget (EParseApi.SAX, "ph-xml-parser-fast", null, null, null));
    a.add (new ParseTarget (EParseApi.SAX, "ph-xml-parser-compact", null, null, null));

    a.add (new ParseTarget (EParseApi.STAX, "jdk", null, null, null));
    a.add (new ParseTarget (EParseApi.STAX, "woodstox", "com.ctc.wstx.stax.WstxInputFactory", "com.fasterxml.woodstox:woodstox-core", null));
    a.add (new ParseTarget (EParseApi.STAX, "aalto", "com.fasterxml.aalto.stax.InputFactoryImpl", "com.fasterxml:aalto-xml", null));
    a.add (new ParseTarget (EParseApi.STAX, "ph-xml-parser-fast", null, null, null));
    a.add (new ParseTarget (EParseApi.STAX, "ph-xml-parser-compact", null, null, null));

    a.add (new ParseTarget (EParseApi.DOM, "jdk", null, null, "deferred node expansion (the JDK default)"));
    a.add (new ParseTarget (EParseApi.DOM, "jdk-nodefer", null, null, "deferred node expansion off"));
    a.add (new ParseTarget (EParseApi.DOM, "xerces", "org.apache.xerces.jaxp.DocumentBuilderFactoryImpl", "xerces:xercesImpl", null));
    a.add (new ParseTarget (EParseApi.DOM,
                            "saxon",
                            "net.sf.saxon.Configuration",
                            "net.sf.saxon:Saxon-HE",
                            "TinyTree (not a W3C DOM), fed by the JDK SAX parser"));
    a.add (new ParseTarget (EParseApi.DOM,
                            "phoxtrot",
                            "com.helger.phoxtrot.xdm.XdmParser",
                            "com.helger.phoxtrot:phoxtrot-xdm",
                            "XDM tree (not a W3C DOM), fed by the JDK SAX parser"));
    a.add (new ParseTarget (EParseApi.DOM, "ph-xml-parser-fast", null, null, "mutable W3C DOM"));
    a.add (new ParseTarget (EParseApi.DOM, "ph-xml-parser-compact", null, null, "read-only W3C DOM"));
    ALL = Collections.unmodifiableList (a);

    try (final InputStream aIS = ParseTargets.class.getClassLoader ().getResourceAsStream (LIBRARY_VERSIONS_FILE))
    {
      if (aIS != null)
        LIBRARY_VERSIONS.load (aIS);
    }
    catch (final IOException ex)
    {
      // versions are "unknown" then
    }
  }

  /** Resolves every external entity and DTD to empty content (StAX) */
  private static final XMLResolver EMPTY_XML_RESOLVER = (sPublicID, sSystemID, sBaseURI, sNamespace) -> new ByteArrayInputStream (new byte [0]);

  private ParseTargets ()
  {}

  /**
   * @param sMavenCoordinates
   *        "groupId:artifactId" of a library on the class path. May be <code>null</code>.
   * @param sProbeClass
   *        A class of the library, for the manifest version as the fallback. May be
   *        <code>null</code>.
   * @return The version of the library (from the build, the pom.properties or the manifest) or
   *         "unknown"
   */
  @NonNull
  public static String getMavenVersion (@Nullable final String sMavenCoordinates, @Nullable final String sProbeClass)
  {
    if (sMavenCoordinates != null)
    {
      final String sVersion = LIBRARY_VERSIONS.getProperty (sMavenCoordinates);
      if (sVersion != null && !sVersion.contains ("${"))
        return sVersion;
    }
    if (sMavenCoordinates != null)
    {
      // The pom.properties survive in the shaded jar, the jar manifests do not
      final String sPath = "META-INF/maven/" + sMavenCoordinates.replace (':', '/') + "/pom.properties";
      try (final InputStream aIS = ParseTargets.class.getClassLoader ().getResourceAsStream (sPath))
      {
        if (aIS != null)
        {
          final Properties aProps = new Properties ();
          aProps.load (aIS);
          final String sVersion = aProps.getProperty ("version");
          if (sVersion != null)
            return sVersion;
        }
      }
      catch (final IOException ex)
      {
        // fall through
      }
    }
    if (sProbeClass != null)
    {
      try
      {
        final String sVersion = Class.forName (sProbeClass, false, ParseTargets.class.getClassLoader ())
                                     .getPackage ()
                                     .getImplementationVersion ();
        if (sVersion != null)
          return sVersion;
      }
      catch (final ClassNotFoundException | LinkageError ex)
      {
        // fall through
      }
    }
    return UNKNOWN_VERSION;
  }

  @NonNull
  private static IParseWorker _createSaxWorker (@NonNull final String sImpl, final boolean bBlockExternal) throws Exception
  {
    final SAXParserFactory aSPF = SaxParseBenchmark.createFactory (sImpl);
    aSPF.setNamespaceAware (true);
    final XMLReader aReader = aSPF.newSAXParser ().getXMLReader ();
    final Workloads.CountingHandler aHandler = new Workloads.CountingHandler ();
    aReader.setContentHandler (aHandler);
    aReader.setErrorHandler (TreeModels.SILENT_ERROR_HANDLER);
    if (bBlockExternal)
      aReader.setEntityResolver (TreeModels.EMPTY_ENTITY_RESOLVER);
    return new IParseWorker ()
    {
      public long parse (final byte @NonNull [] aBytes, @Nullable final String sSystemID) throws Exception
      {
        aHandler.reset ();
        final InputSource aIS = new InputSource (new ByteArrayInputStream (aBytes));
        aIS.setSystemId (sSystemID);
        aReader.parse (aIS);
        return aHandler.getCount ();
      }

      @NonNull
      public ParseCounts getCounts ()
      {
        return aHandler.getCounts ();
      }
    };
  }

  @NonNull
  private static IParseWorker _createPullWorker () throws Exception
  {
    final MXParser aParser = new MXParser ();
    aParser.setFeature (XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
    final ParseCounts aCounts = new ParseCounts ();
    return new IParseWorker ()
    {
      public long parse (final byte @NonNull [] aBytes, @Nullable final String sSystemID) throws Exception
      {
        return Workloads.parsePull (aParser, aBytes, aCounts);
      }

      @NonNull
      public ParseCounts getCounts ()
      {
        return aCounts;
      }
    };
  }

  @NonNull
  private static IParseWorker _createStaxWorker (@NonNull final String sImpl, final boolean bBlockExternal)
  {
    final XMLInputFactory aFactory = StaxParseBenchmark.createFactory (sImpl);
    // the StAX defaults, set explicitly so that every implementation runs with the same settings
    aFactory.setProperty (XMLInputFactory.IS_NAMESPACE_AWARE, Boolean.TRUE);
    aFactory.setProperty (XMLInputFactory.IS_VALIDATING, Boolean.FALSE);
    aFactory.setProperty (XMLInputFactory.IS_COALESCING, Boolean.FALSE);
    aFactory.setProperty (XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.TRUE);
    if (bBlockExternal)
      aFactory.setXMLResolver (EMPTY_XML_RESOLVER);
    final ParseCounts aCounts = new ParseCounts ();
    return new IParseWorker ()
    {
      public long parse (final byte @NonNull [] aBytes, @Nullable final String sSystemID) throws Exception
      {
        return Workloads.parseStax (aFactory, aBytes, sSystemID, aCounts);
      }

      @NonNull
      public ParseCounts getCounts ()
      {
        return aCounts;
      }
    };
  }

  @NonNull
  private static IParseWorker _createTreeWorker (@NonNull final String sImpl, final boolean bBlockExternal) throws Exception
  {
    final ITreeModel aModel = TreeModels.create (sImpl, bBlockExternal);
    final ParseCounts aCounts = new ParseCounts ();
    return new IParseWorker ()
    {
      public long parse (final byte @NonNull [] aBytes, @Nullable final String sSystemID) throws Exception
      {
        return aModel.traverse (aModel.build (aBytes, sSystemID), aCounts);
      }

      @NonNull
      public ParseCounts getCounts ()
      {
        return aCounts;
      }
    };
  }

  /**
   * @return All targets in a fixed order (by API, then implementation)
   */
  @NonNull
  public static List <ParseTarget> getAll ()
  {
    return ALL;
  }

  /**
   * @param sID
   *        "api:implementation"
   * @return The target or <code>null</code>
   */
  @Nullable
  public static ParseTarget getFromIDOrNull (@Nullable final String sID)
  {
    for (final ParseTarget aTarget : ALL)
      if (aTarget.getID ().equals (sID))
        return aTarget;
    return null;
  }
}
