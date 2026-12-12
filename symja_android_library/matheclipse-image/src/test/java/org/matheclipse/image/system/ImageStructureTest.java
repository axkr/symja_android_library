package org.matheclipse.image.system;

import org.junit.jupiter.api.Test;

/** Rewriting an image through a Symja function, and cutting it up. */
public class ImageStructureTest extends AbstractTestCase {

  @Test
  public void imageApplyRewritesEverySample() {
    check("ImageData(ImageApply(1-#&,Image({{0.0,1.0}})),\"Byte\")", "{{255,0}}");
    check("ImageData(ImageApply(0.5&,Image({{0.0,1.0}})),\"Byte\")", "{{128,128}}");
  }

  /**
   * The result has as many channels as f returns: a color for every gray sample widens the image
   * to RGB, Max of every color narrows it to gray.
   */
  @Test
  public void imageApplyTakesItsChannelsFromTheResult() {
    check("ImageData(ImageApply(If(#==0,{1,1,1},{1,0,0})&, Image({{0,1},{1,0}})))", //
        "{{{1.0,1.0,1.0},{1.0,0.0,0.0}},{{1.0,0.0,0.0},{1.0,1.0,1.0}}}");
    check("ImageChannels(ImageApply(If(#==0,{1,1,1},{1,0,0})&, Image({{0,1},{1,0}})))", //
        "3");
    check("ImageData(ImageApply(Max, Image({{{1,0,0},{0,1,0}}})))", //
        "{{1.0,1.0}}");
    check("ImageChannels(ImageApply(Max, Image({{{1,0,0},{0,1,0}}})))", //
        "1");
    // a masked out gray pixel is repeated into r, g and b
    check("ImageData(ImageApply({#,0,0}&, Image({{0.0,1.0}}), Masking->{{1,0}}),\"Byte\")", //
        "{{{0,0,0},{255,255,255}}}");
    // two channels are no image
    check("Head(ImageApply({#,#}&, Image({{0.0,1.0}})))", //
        "ImageApply");
  }

  @Test
  public void imageApplyOnAColorImageGetsAChannelList() {
    check("ImageData(ImageApply(Reverse,Image({{{1.0,0.5,0.0}}})),\"Byte\")", //
        "{{{0,128,255}}}");
  }

  /**
   * <code>Masking</code> applies the function where the mask is positive and passes every other
   * pixel through. A smaller mask is centred on the image, and a graphic is drawn at the image's
   * size, its drawn pixels being the included ones.
   */
  @Test
  public void imageApplyMasking() {
    check("ImageData(ImageApply(1-#&,Image({{0.25,0.5},{0.75,0.0}}),"
        + "Masking->Image({{1,0},{0,1}})),\"Byte\")", //
        "{{191,128},{191,255}}");
    check("ImageData(ImageApply(1-#&,Image({{0.25,0.5},{0.75,0.0}}),Masking->{{1,0},{0,1}}),"
        + "\"Byte\")", //
        "{{191,128},{191,255}}");
    // All and None restrict nothing
    check("ImageData(ImageApply(1-#&,Image({{0.25,0.5}}),Masking->All),\"Byte\")", //
        "{{191,128}}");
    check("ImageData(ImageApply(1-#&,Image({{0.25,0.5}}),Masking->None),\"Byte\")", //
        "{{191,128}}");
    // a one pixel mask is the centre pixel
    check("ImageData(ImageApply(1-#&,Image({{0.0,0.0,0.0},{0.0,0.0,0.0},{0.0,0.0,0.0}}),"
        + "Masking->Image({{1}})),\"Byte\")", //
        "{{0,0,0},{0,255,0},{0,0,0}}");
    // a colour pixel left out keeps its channels
    check("ImageData(ImageApply(Reverse,Image({{{1.0,0.5,0.0},{1.0,0.5,0.0}}}),"
        + "Masking->Image({{1,0}})),\"Byte\")", //
        "{{{0,128,255},{255,128,0}}}");
    // a disk changes the middle of the image and leaves its corners
    check("d=ImageData(ImageApply(1-#&,ConstantImage(0.0,{11,11}),"
        + "Masking->Graphics(Disk({0,0},1))),\"Byte\");{d[[1,1]],d[[11,11]],d[[6,6]]}", //
        "{0,0,255}");
    check("ImageApply(1-#&,Image({{0.5}}),Foo->1)//Head", //
        "ImageApply");
  }

  /** <code>Interleaving -&gt; False</code> hands the function every channel value on its own. */
  @Test
  public void imageApplyInterleavingFalse() {
    check("ImageData(ImageApply(1-#&, Image({{{0.25,0.5,1.0}}}), Interleaving->False))", //
        "{{{0.75,0.5,0.0}}}");
    // the alpha channel is carried through
    check("ImageData(ImageApply(2*#&, Image({{{0.2,0.4,0.1,0.5}}}), Interleaving->False))", //
        "{{{0.4,0.8,0.2,0.5}}}");
    check("ImageData(ImageApply(1-#&, Image({{{0.25,0.5,1.0},{0.0,0.0,0.0}}}), "
        + "Interleaving->False, Masking->{{1,0}}))", //
        "{{{0.75,0.5,0.0},{0.0,0.0,0.0}}}");
    // a gray image is the same either way
    check("ImageData(ImageApply(1-#&, Image({{0.25, 0.5}}), Interleaving->False))", //
        "{{0.75,0.5}}");
    check("ImageData(ImageApply(Max, Image({{{0.2,0.4,0.1}}}), Interleaving->True))", //
        "{{0.4}}");
  }

  @Test
  public void imageApplyInterpolatingFunction() {
    check("f = Interpolation({{0., 1.}, {1., 0.}}, InterpolationOrder->1); "
        + "ImageData(ImageApply(f, Image({{0.25, 0.75}})))", //
        "{{0.75,0.25}}");
    check("f = Interpolation({{0., 0.}, {0.5, 0.25}, {1., 1.}}, InterpolationOrder->1); "
        + "ImageData(ImageApply(f, Image({{{0.25, 0.75, 0.5}}}), Interleaving->False))", //
        "{{{0.125,0.625,0.25}}}");
  }

  /** <code>RandomImage(spec, size)</code> - a Real32 image of random samples. */
  @Test
  public void randomImage() {
    check("img = RandomImage(2, {4, 3}); {ImageDimensions(img), ImageType(img), "
        + "ImageChannels(img)}", //
        "{{4,3},Real32,1}");
    check("d = ImageData(RandomImage({-1, 1}, {5, 4})); {Dimensions(d), -1 <= Min(d), "
        + "Max(d) <= 1}", //
        "{{4,5},True,True}");
    check("ImageData(RandomImage({0.5, 0.5}, {2, 1}))", //
        "{{0.5,0.5}}");
    check("ImageDimensions(RandomImage(1, 3))", //
        "{3,3}");
    check("d = ImageData(RandomImage(NormalDistribution(10, 0.01), {3, 2})); "
        + "{Dimensions(d), 9 < Min(d), Max(d) < 11}", //
        "{{2,3},True,True}");
    check("img = RandomImage(1, {3, 2}, ColorSpace -> \"RGB\"); "
        + "{Dimensions(ImageData(img)), ImageChannels(img), ImageColorSpace(img)}", //
        "{{2,3,3},3,RGB}");
    // RandomVariate: Parameter y at position 1 in PoissonDistribution(y) is expected to be
    // positive.
    check("RandomImage(PoissonDistribution(y), {3, 3})", //
        "RandomImage(PoissonDistribution(y),{3,3})");
    check("RandomImage(a, {2, 2})", //
        "RandomImage(a,{2,2})");
    check("RandomImage(1, {0, 2})", //
        "RandomImage(1,{0,2})");
    // RandomImage: Unknown option foo->1 in RandomImage(1,{2,2},foo->1).
    check("RandomImage(1, {2, 2}, Foo -> 1)", //
        "RandomImage(1,{2,2},foo->1)");
  }

  /** The type of <code>ConstantImage</code> and <code>RandomImage</code>, and its options. */
  @Test
  public void imageTypeArguments() {
    check("ImageType(ConstantImage(Green, {4, 4}, \"Byte\"))", //
        "Byte");
    check("ImageType(ConstantImage(0.25, {4, 4}))", //
        "Real32");
    check("ImageDimensions(ConstantImage(0.25, {5, 3}, ImageSize->40))", //
        "{5,3}");
    check("ImageType(RandomImage(1, 6, \"Byte\"))", //
        "Byte");
    check("ImageDimensions(RandomImage(1, {2, 5}, \"Bit\"))", //
        "{2,5}");
    check("ImageData(ConstantImage(RGBColor(0, 0.25, 1), {2, 1}), Automatic, Interleaving->False)", //
        "{{{0.0,0.0}},{{0.25,0.25}},{{1.0,1.0}}}");
  }

  /** The morphological filters of arrays and <code>CrossingDetect</code>. */
  @Test
  public void morphologyOfArrays() {
    check("Dilation({2, 7, 1}, 1, Padding->9)", //
        "{9,7,9}");
    check("Erosion({2, 7, 1}, 1, Padding->-1)", //
        "{-1,1,-1}");
    check("Dilation({2, 7, 1, 1}, 1)", //
        "{7,7,7,1}");
    check("Normal(CrossingDetect({2, -3, 0, 5}))", //
        "{1,0,0,0}");
    check("Normal(CrossingDetect({{1, 1}, {1, -1}}))", //
        "{{1,1},{1,0}}");
    check("Normal(CrossingDetect({{1, 1}, {1, -1}}, CornerNeighbors->False))", //
        "{{0,1},{1,0}}");
    check("ImageType(CrossingDetect(Image({{0.25, -0.25}})))", //
        "Bit");
  }

  /** <code>ConstantImage(v, size)</code> - every pixel the same, grey or coloured. */
  @Test
  public void constantImage() {
    check("ImageDimensions(ConstantImage(Red,{3,2}))", //
        "{3,2}");
    check("ImageData(ConstantImage(Red,2),\"Byte\")", //
        "{{{255,0,0},{255,0,0}},{{255,0,0},{255,0,0}}}");
    check("ImageData(ConstantImage(0.5,{2,1}),\"Byte\")", //
        "{{128,128}}");
    check("ImageData(ConstantImage({0.0,1.0,0.0},1),\"Byte\")", //
        "{{{0,255,0}}}");
  }

  /** The neighbourhood is a matrix, extended past the border by repeating the edge sample. */
  @Test
  public void imageFilterGetsTheNeighbourhood() {
    check("ImageData(ImageFilter(Max(Flatten(#))&,Image({{0.0,1.0},{0.0,0.0}}),1),\"Byte\")", //
        "{{255,255},{255,255}}");
    check("ImageData(ImageFilter(Min(Flatten(#))&,Image({{1.0,1.0},{1.0,0.0}}),1),\"Byte\")", //
        "{{0,0},{0,0}}");
  }

  /**
   * The channels of a color image are filtered one by one; <code>Interleaving -&gt; True</code>
   * gives the function the whole pixels.
   */
  @Test
  public void imageFilterInterleaving() {
    check("ImageData(ImageFilter(Max(Flatten(#))&,Image({{{0.2,0.8,0.4},{0.6,0.0,1.0}}}),1),"
        + "\"Byte\")", //
        "{{{153,204,255},{153,204,255}}}");
    check("ImageData(ImageFilter(Max(Flatten(#))&,Image({{{0.2,0.8,0.4},{0.6,0.0,1.0}}}),1,"
        + "Interleaving->False),\"Byte\")", //
        "{{{153,204,255},{153,204,255}}}");
    // the last pixel of the 3x3 block, which repeats the right edge
    check("ImageData(ImageFilter(Last(Flatten(#,1))&,Image({{{0.2,0.8,0.4},{0.6,0.0,1.0}}}),1,"
        + "Interleaving->True),\"Byte\")", //
        "{{{153,0,255},{153,0,255}}}");
    // the function returns the channels of the new pixel
    check("ImageData(ImageFilter(Reverse(#[[2,2]])&,Image({{{0.2,0.8,0.4},{0.6,0.0,1.0}}}),1,"
        + "Interleaving->True),\"Byte\")", //
        "{{{102,204,51},{255,0,153}}}");
    // the alpha channel is filtered like the colors
    check("ImageData(ImageFilter(Max(Flatten(#))&,"
        + "Image({{{0.2,0.8,0.4,1.0},{0.6,0.0,1.0,0.2}}},ColorSpace->\"RGB\"),1),\"Byte\")", //
        "{{{153,204,255,255},{153,204,255,255}}}");
    check("ImageData(ImageFilter(Last(Flatten(#,1))&,"
        + "Image({{{0.2,0.8,0.4,1.0},{0.6,0.0,1.0,0.2}}},ColorSpace->\"RGB\"),1,"
        + "Interleaving->True),\"Byte\")", //
        "{{{153,0,255,51},{153,0,255,51}}}");
    // an option which isn't supported, an option value which isn't True or False
    check("Head(ImageFilter(Max(Flatten(#))&,Image({{0.5}}),1,Padding->0))", //
        "ImageFilter");
    check("Check(ImageFilter(Max(Flatten(#))&,Image({{0.5}}),1,Interleaving->3),"
        + "failed,ImageFilter::opttf)", //
        "failed");
    check("Check(ImageFilter(Max(Flatten(#))&,Image({{0.5}}),1,2),failed,ImageFilter::nonopt)", //
        "failed");
    check("Check(ImageFilter(Max(Flatten(#))&,Image({{0.5}}),1,Method->2),"
        + "failed,ImageFilter::optx)", //
        "failed");
  }

  @Test
  public void imageFilterOfRadiusZeroIsImageApply() {
    check("ImageData(ImageFilter(1-#[[1,1]]&,Image({{0.0,1.0}}),0),\"Byte\")", //
        "{{255,0}}");
  }

  /** <code>ImageScan</code> is run for its side effects and returns Null. */
  @Test
  public void imageScanReturnsNull() {
    // note: not "total", which relaxed syntax resolves to the built-in Total
    check("acc=0;ImageScan((acc+=#)&,Image({{0.0,1.0}}));acc", "1.0");
  }

  @Test
  public void imagePartitionCutsIntoBlocks() {
    check("Dimensions(ImagePartition(Image(ConstantArray(0.0,{4,6})),2))", "{2,3}");
    check("ImageDimensions(ImagePartition(Image(ConstantArray(0.0,{4,6})),2)[[1,1]])", "{2,2}");
  }

  /** A block that would run past the right or bottom edge is dropped. */
  @Test
  public void aPartialBlockIsDropped() {
    check("Dimensions(ImagePartition(Image(ConstantArray(0.0,{5,5})),2))", "{2,2}");
  }

  @Test
  public void imagePartitionTakesAnOffset() {
    check("Dimensions(ImagePartition(Image(ConstantArray(0.0,{4,4})),2,1))", "{3,3}");
  }

  @Test
  public void imageAssembleJoinsTheBlocks() {
    check("ImageDimensions(ImageAssemble({{Image({{0.0,0.0}}),Image({{1.0,1.0}})}}))", //
        "{4,1}");
    check("ImageData(ImageAssemble({{Image({{0.0}}),Image({{1.0}})}}),\"Byte\")", //
        "{{0,255}}");
    check("ImageDimensions(ImageAssemble({{Image({{0.0}})},{Image({{1.0}})}}))", //
        "{1,2}");
  }

  /** A flat list of images is one row. */
  @Test
  public void aFlatListIsARow() {
    check("ImageDimensions(ImageAssemble({Image({{0.0}}),Image({{1.0}})}))", "{2,1}");
  }

  @Test
  public void blocksThatDoNotLineUpDoNotAssemble() {
    check("ImageAssemble({{Image({{0.0}}),Image({{1.0},{1.0}})}})", //
        "ImageAssemble({{Image(Dimensions: 1,1 Transparency: 1),Image(Dimensions: 1,2 Transparency: 1)}})");
  }

  /**
   * An image goes out to a front end as <code>Image(data, "type", options)</code>, whose pixels can
   * be read: its string form is only a summary, and the WLJS notebook could neither show it nor
   * texture a plot with it.
   */
  @Test
  public void testImageIsExportedWithItsPixels() {
    check("json=ExportString(Texture(Image({{0,1},{1,0}},\"Bit\")),\"ExpressionJSON\",\"Compact\"->True);"
        + "{StringContainsQ(json,\"'Bit'\"),StringContainsQ(json,\"Dimensions\")}", //
        "{True,False}");
  }

  /**
   * What the WLJS notebook asks of an image before it shows one: its properties through
   * <code>Information</code>, the same picture as a <code>"Byte"</code> image, and a
   * <code>MakeBoxes</code> rule written for <code>Image(data, type, ...)</code> applied to the
   * image object.
   */
  @Test
  public void testTheNotebookCanShowAnImage() {
    check("Information(Image({{0,1},{1,0}},\"Bit\"),\"DataType\")", //
        "Bit");
    check("Information(Image({{0,1},{1,0}},\"Bit\"))[\"Dimensions\"]", //
        "{2,2}");
    check("ImageType(Image(Image({{0,1},{1,0}},\"Bit\"),\"Byte\",Interleaving->True))", //
        "Byte");
    check("Unprotect(Image);Image /: MakeBoxes(i:Image(_,t_,___),StandardForm) := t;"
        + "ToBoxes(Image({{0,1},{1,0}},\"Bit\"),StandardForm)", //
        "Bit");
    check("Image /: MakeBoxes(i:Image(_,t_,___),StandardForm) =.;"
        + "ToBoxes(Image({{0,1},{1,0}},\"Bit\"),StandardForm)===\"Bit\"", //
        "False");
  }


  @Test
  public void testColorize() {
    // label k of n gets the colour of f((2*k-1)/(2*n)); the label 0 is black
    check("ImageData(Colorize({{0, 1, 2}}, ColorFunction -> GrayLevel), \"Byte\")", //
        "{{{0,0,0},{63,63,63},{191,191,191}}}");
    check("ImageData(Colorize({{2, 0}}, ColorFunction -> Hue), \"Byte\")", //
        "{{{127,0,255},{0,0,0}}}");
    check("ImageType(Colorize({{0, 1}, {1, 3}}))", //
        "Byte");
  }

  @Test
  public void testImageCropPadding() {
    // centred, the image keeps its channels; the padding fills the rest
    check("ImageData(ImageCrop(Image({{0.5, 0.25}}), {3, 2}, Padding -> 1))", //
        "{{1.0,1.0,1.0},\n {0.5,0.25,1.0}}");
    // {-1, -1} puts it at the bottom left
    check("ImageData(ImageCrop(Image({{0.5, 0.25}}), {3, 2}, {-1, -1}, Padding -> 0))", //
        "{{0.0,0.0,0.0},\n {0.5,0.25,0.0}}");
    // a direction in which the image is larger is cut as without padding
    check("img = Image(Table(i/8.0 + j/64.0, {i, 3}, {j, 4})); "
        + "ImageData(ImageCrop(img, {6, 2}, Padding -> 0))[[All, 2 ;; 5]] == "
        + "ImageData(ImageCrop(img, {4, 2}))", //
        "True");
    check("ImageData(ImageCrop(Image({{0.5, 0.25}}), {2, 1}, Padding -> 0)) == "
        + "ImageData(Image({{0.5, 0.25}}))", //
        "True");
    // the samples of a Byte image stay in its range
    check("ImageData(ImageCrop(Image({{7, 9}}, \"Byte\"), {3, 1}, {-1, 0}, Padding -> 3), \"Byte\")", //
        "{{7,9,255}}");
  }
}
