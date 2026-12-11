# Release shrinking rules. Libraries bring their own consumer rules; these cover
# what Leafline itself reads or writes by reflection.

# Saved catalogs are stored as Gson JSON, which maps fields by name. Renaming or
# removing them would lose every catalog a reader has added.
-keepclassmembers class com.jdluu.leafline.opds.model.OpdsFeedSource {
    <fields>;
    <init>(...);
}

# NavigatorTocTitles hands Readium's navigator its chapter titles by writing this field,
# so a book with thousands of chapters does not freeze the reader while Readium builds them.
-keepclassmembers class org.readium.r2.navigator.epub.EpubNavigatorFragment {
    kotlin.Lazy tableOfContentsTitleByHref$delegate;
}
