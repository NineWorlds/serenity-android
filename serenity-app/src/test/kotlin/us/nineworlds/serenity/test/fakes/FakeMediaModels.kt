package us.nineworlds.serenity.test.fakes

import us.nineworlds.serenity.common.media.model.ICountry
import us.nineworlds.serenity.common.media.model.IDirectory
import us.nineworlds.serenity.common.media.model.IDirector
import us.nineworlds.serenity.common.media.model.IGenre
import us.nineworlds.serenity.common.media.model.ILocation
import us.nineworlds.serenity.common.media.model.IMedia
import us.nineworlds.serenity.common.media.model.IMediaContainer
import us.nineworlds.serenity.common.media.model.ITrack
import us.nineworlds.serenity.common.media.model.IVideo
import us.nineworlds.serenity.common.media.model.IWriter
import us.nineworlds.serenity.common.media.model.IRole

/**
 * Plain-data fakes for the media wire models used by repository/ViewModel contract
 * tests. Unlike MockK stubs these carry sensible dummy defaults, so tests only
 * override the fields they actually assert on.
 *
 * The wire interfaces are Java interfaces exposing java.util.List, which maps to
 * Kotlin's MutableList — hence MutableList throughout. [JvmField] backs the
 * properties whose names collide with interface getters (getKey/getTitle/...)
 * so the explicit interface methods provide the JVM contract.
 */
class FakeMediaContainer(
    title1: String? = null,
    title2: String? = null,
    size: Int = 0,
    mediaTagVersion: Long = 0L,
    directories: MutableList<IDirectory> = mutableListOf(),
    videos: MutableList<IVideo> = mutableListOf(),
    art: String? = null,
) : IMediaContainer {

    @JvmField
    var title1: String? = title1

    @JvmField
    var title2: String? = title2

    @JvmField
    var directoryList: MutableList<IDirectory> = directories

    @JvmField
    var size: Int = size

    @JvmField
    var allowSync: Int = 0

    @JvmField
    var identifier: String? = null

    @JvmField
    var mediaTagPrefix: String? = null

    @JvmField
    var mediaTagVersion: Long = mediaTagVersion

    @JvmField
    var videoList: MutableList<IVideo> = videos

    @JvmField
    var art: String? = art

    @JvmField
    var sortAsc: Int = 0

    @JvmField
    var content: String? = null

    @JvmField
    var viewGroup: String? = null

    @JvmField
    var viewMode: Int = 0

    @JvmField
    var parentPosterUrl: String? = null

    @JvmField
    var trackList: MutableList<ITrack> = mutableListOf()

    @JvmField
    var parentIndex: String? = null

    override fun getTitle1(): String? = title1

    override fun setTitle1(title1: String?) {
        this.title1 = title1
    }

    override fun getTitle2(): String? = title2

    override fun setTitle2(title2: String?) {
        this.title2 = title2
    }

    override fun getDirectories(): MutableList<IDirectory> = directoryList

    override fun setDirectories(directory: MutableList<IDirectory>) {
        directoryList = directory
    }

    override fun getSize(): Int = size

    override fun setSize(size: Int) {
        this.size = size
    }

    override fun getAllowSync(): Int = allowSync

    override fun setAllowSync(allowSync: Int) {
        this.allowSync = allowSync
    }

    override fun getIdentifier(): String? = identifier

    override fun setIdentifier(identifier: String?) {
        this.identifier = identifier
    }

    override fun getMediaTagPrefix(): String? = mediaTagPrefix

    override fun setMediaTagPrefix(mediaTagPrefix: String?) {
        this.mediaTagPrefix = mediaTagPrefix
    }

    override fun getMediaTagVersion(): Long = mediaTagVersion

    override fun setMediaTagVersion(mediaTagVersion: Long) {
        this.mediaTagVersion = mediaTagVersion
    }

    override fun setMediaTagVersion(mediaTagVersion: Int) {
        this.mediaTagVersion = mediaTagVersion.toLong()
    }

    override fun getArt(): String? = art

    override fun setArt(art: String?) {
        this.art = art
    }

    override fun getSortAsc(): Int = sortAsc

    override fun setSortAsc(sortAsc: Int) {
        this.sortAsc = sortAsc
    }

    override fun getContent(): String? = content

    override fun setContent(content: String?) {
        this.content = content
    }

    override fun getViewGroup(): String? = viewGroup

    override fun setViewGroup(viewGroup: String?) {
        this.viewGroup = viewGroup
    }

    override fun getViewMode(): Int = viewMode

    override fun setViewMode(viewMode: Int) {
        this.viewMode = viewMode
    }

    override fun getVideos(): MutableList<IVideo> = videoList

    override fun setVideos(videos: MutableList<IVideo>) {
        videoList = videos
    }

    override fun getParentPosterURL(): String? = parentPosterUrl

    override fun setParentPosterURL(parentPosterURL: String?) {
        this.parentPosterUrl = parentPosterURL
    }

    override fun getTracks(): MutableList<ITrack> = trackList

    override fun setTracks(tracks: MutableList<ITrack>) {
        trackList = tracks
    }

    override fun getParentIndex(): String? = parentIndex

    override fun setParentIndex(parentIndex: String?) {
        this.parentIndex = parentIndex
    }
}

class FakeVideo(
    key: String? = null,
    title: String? = null,
    type: String? = "movie",
    summary: String? = null,
    viewOffset: Long = 0L,
    duration: Long = 0L,
    viewCount: Int = 0,
    rating: Double = 0.0,
    year: String? = null,
    contentRating: String? = null,
    thumbNailImageKey: String? = null,
    backgroundImageKey: String? = null,
    seriesName: String? = null,
    studio: String? = null,
    tagLine: String? = null,
    directPlayUrl: String? = null,
) : IVideo {

    @JvmField
    var key: String? = key

    @JvmField
    var type: String? = type

    @JvmField
    var grandParentTitle: String? = null

    @JvmField
    var grandParentThumbNailImageKey: String? = null

    @JvmField
    var actorList: MutableList<IRole> = mutableListOf()

    @JvmField
    var backgroundImageKey: String? = backgroundImageKey

    @JvmField
    var contentRating: String? = contentRating

    @JvmField
    var countryList: MutableList<ICountry> = mutableListOf()

    @JvmField
    var directorList: MutableList<IDirector> = mutableListOf()

    @JvmField
    var duration: Long = duration

    @JvmField
    var genreList: MutableList<IGenre> = mutableListOf()

    @JvmField
    var mediaList: MutableList<IMedia> = mutableListOf()

    @JvmField
    var originallyAvailableDate: String? = null

    @JvmField
    var summary: String? = summary

    @JvmField
    var tagLine: String? = tagLine

    @JvmField
    var thumbNailImageKey: String? = thumbNailImageKey

    @JvmField
    var timeAdded: Long = 0L

    @JvmField
    var timeUpdated: Long = 0L

    @JvmField
    var title: String? = title

    @JvmField
    var titleSort: String? = title

    @JvmField
    var viewCount: Int = viewCount

    @JvmField
    var viewOffset: Long = viewOffset

    @JvmField
    var ratingKey: String? = key

    @JvmField
    var parentThumbNailImageKey: String? = null

    @JvmField
    var studio: String? = studio

    @JvmField
    var rating: Double = rating

    @JvmField
    var parentKey: String? = null

    @JvmField
    var episode: String? = null

    @JvmField
    var season: String? = null

    @JvmField
    var directPlayUrl: String? = directPlayUrl

    @JvmField
    var seriesName: String? = seriesName

    @JvmField
    var year: String? = year

    @JvmField
    var writerList: MutableList<IWriter> = mutableListOf()

    override fun getKey(): String? = key

    override fun setKey(key: String?) {
        this.key = key
    }

    override fun getType(): String? = type

    override fun setType(type: String?) {
        this.type = type
    }

    override fun getGrandParentTitle(): String? = grandParentTitle

    override fun setGrandParentTitle(grandParentTitle: String?) {
        this.grandParentTitle = grandParentTitle
    }

    override fun getGrandParentThumbNailImageKey(): String? = grandParentThumbNailImageKey

    override fun setGrandParentThumbNailImageKey(grandParentThumbNailImageKey: String?) {
        this.grandParentThumbNailImageKey = grandParentThumbNailImageKey
    }

    override fun getActors(): MutableList<IRole> = actorList

    override fun setActors(actors: MutableList<IRole>) {
        actorList = actors
    }

    override fun getBackgroundImageKey(): String? = backgroundImageKey

    override fun setBackgroundImageKey(backgroundImageKey: String?) {
        this.backgroundImageKey = backgroundImageKey
    }

    override fun getContentRating(): String? = contentRating

    override fun setContentRating(contentRating: String?) {
        this.contentRating = contentRating
    }

    override fun getCountries(): MutableList<ICountry> = countryList

    override fun setCountries(countries: MutableList<ICountry>) {
        countryList = countries
    }

    override fun getDirectors(): MutableList<IDirector> = directorList

    override fun setDirectors(directors: MutableList<IDirector>) {
        directorList = directors
    }

    override fun getDuration(): Long = duration

    override fun setDuration(duration: Long) {
        this.duration = duration
    }

    override fun getGenres(): MutableList<IGenre> = genreList

    override fun setGenres(genres: MutableList<IGenre>) {
        genreList = genres
    }

    override fun getMedias(): MutableList<IMedia> = mediaList

    override fun setMedias(medias: MutableList<IMedia>) {
        mediaList = medias
    }

    override fun getOriginallyAvailableDate(): String? = originallyAvailableDate

    override fun setOriginallyAvailableDate(originallyAvailableDate: String?) {
        this.originallyAvailableDate = originallyAvailableDate
    }

    override fun getSummary(): String? = summary

    override fun setSummary(summary: String?) {
        this.summary = summary
    }

    override fun getTagLine(): String? = tagLine

    override fun setTagLine(tagLine: String?) {
        this.tagLine = tagLine
    }

    override fun getThumbNailImageKey(): String? = thumbNailImageKey

    override fun setThumbNailImageKey(thumbNailImageKey: String?) {
        this.thumbNailImageKey = thumbNailImageKey
    }

    override fun getTimeAdded(): Long = timeAdded

    override fun setTimeAdded(timeAdded: Long) {
        this.timeAdded = timeAdded
    }

    override fun getTimeUpdated(): Long = timeUpdated

    override fun setTimeUpdated(timeUpdated: Long) {
        this.timeUpdated = timeUpdated
    }

    override fun getTitle(): String? = title

    override fun setTitle(title: String?) {
        this.title = title
    }

    override fun getTitleSort(): String? = titleSort

    override fun setTitleSort(titleSort: String?) {
        this.titleSort = titleSort
    }

    override fun getViewCount(): Int = viewCount

    override fun setViewCount(viewCount: Int) {
        this.viewCount = viewCount
    }

    override fun getViewOffset(): Long = viewOffset

    override fun setViewOffset(viewOffset: Long) {
        this.viewOffset = viewOffset
    }

    override fun getWriters(): MutableList<IWriter> = writerList

    override fun setWriters(writers: MutableList<IWriter>) {
        writerList = writers
    }

    override fun getYear(): String? = year

    override fun setYear(year: String?) {
        this.year = year
    }

    override fun getRatingKey(): String? = ratingKey

    override fun setRatingKey(ratingKey: String?) {
        this.ratingKey = ratingKey
    }

    override fun getParentThumbNailImageKey(): String? = parentThumbNailImageKey

    override fun setParentThumbNailImageKey(parentThumbNailImageKey: String?) {
        this.parentThumbNailImageKey = parentThumbNailImageKey
    }

    override fun getStudio(): String? = studio

    override fun setStudio(studio: String?) {
        this.studio = studio
    }

    override fun getRating(): Double = rating

    override fun setRating(rating: Double) {
        this.rating = rating
    }

    override fun getParentKey(): String? = parentKey

    override fun setParentKey(parentKey: String?) {
        this.parentKey = parentKey
    }

    override fun getEpisode(): String? = episode

    override fun setEpisode(episode: String?) {
        this.episode = episode
    }

    override fun getSeason(): String? = season

    override fun setSeason(season: String?) {
        this.season = season
    }

    override fun getDirectPlayUrl(): String? = directPlayUrl

    override fun setDirectPlayUrl(url: String?) {
        this.directPlayUrl = url
    }

    override fun getSeriesName(): String? = seriesName

    override fun setSeriesName(seriesName: String?) {
        this.seriesName = seriesName
    }
}

class FakeDirectory(
    key: String? = null,
    ratingKey: String? = key,
    title: String? = null,
    type: String? = "show",
    summary: String? = null,
    leafCount: String? = null,
    viewedLeafCount: String? = null,
    rating: String? = null,
    year: String? = null,
    contentRating: String? = null,
    studio: String? = null,
    art: String? = null,
) : IDirectory {

    @JvmField
    var key: String? = key

    @JvmField
    var thumb: String? = null

    @JvmField
    var banner: String? = null

    @JvmField
    var secondary: Int = 0

    @JvmField
    var genreList: MutableList<IGenre> = mutableListOf()

    @JvmField
    var ratingKey: String? = ratingKey

    @JvmField
    var studio: String? = studio

    @JvmField
    var rating: String? = rating

    @JvmField
    var year: String? = year

    @JvmField
    var contentRating: String? = contentRating

    @JvmField
    var summary: String? = summary

    @JvmField
    var leafCount: String? = leafCount

    @JvmField
    var viewedLeafCount: String? = viewedLeafCount

    @JvmField
    var title: String? = title

    @JvmField
    var art: String? = art

    @JvmField
    var refreshing: Int = 0

    @JvmField
    var type: String? = type

    @JvmField
    var agent: String? = null

    @JvmField
    var scanner: String? = null

    @JvmField
    var language: String? = null

    @JvmField
    var uuid: String? = null

    @JvmField
    var updatedAt: Long = 0L

    @JvmField
    var createdAt: Long = 0L

    @JvmField
    var locationList: MutableList<ILocation> = mutableListOf()

    @JvmField
    var prompt: String? = null

    @JvmField
    var search: String? = null

    override fun getKey(): String? = key

    override fun setKey(key: String?) {
        this.key = key
    }

    override fun getThumb(): String? = thumb

    override fun setThumb(thumb: String?) {
        this.thumb = thumb
    }

    override fun getBanner(): String? = banner

    override fun setBanner(banner: String?) {
        this.banner = banner
    }

    override fun getSecondary(): Int = secondary

    override fun setSecondary(secondary: Int) {
        this.secondary = secondary
    }

    override fun getGenres(): MutableList<IGenre> = genreList

    override fun setGenres(genres: MutableList<IGenre>) {
        genreList = genres
    }

    override fun getRatingKey(): String? = ratingKey

    override fun setRatingKey(ratingKey: String?) {
        this.ratingKey = ratingKey
    }

    override fun getStudio(): String? = studio

    override fun setStudio(studio: String?) {
        this.studio = studio
    }

    override fun getRating(): String? = rating

    override fun setRating(rating: String?) {
        this.rating = rating
    }

    override fun getYear(): String? = year

    override fun setYear(year: String?) {
        this.year = year
    }

    override fun getContentRating(): String? = contentRating

    override fun setContentRating(contentRating: String?) {
        this.contentRating = contentRating
    }

    override fun getSummary(): String? = summary

    override fun setSummary(summary: String?) {
        this.summary = summary
    }

    override fun getLeafCount(): String? = leafCount

    override fun setLeafCount(leafCount: String?) {
        this.leafCount = leafCount
    }

    override fun getViewedLeafCount(): String? = viewedLeafCount

    override fun setViewedLeafCount(viewedLeafCount: String?) {
        this.viewedLeafCount = viewedLeafCount
    }

    override fun getTitle(): String? = title

    override fun setTitle(title: String?) {
        this.title = title
    }

    override fun getArt(): String? = art

    override fun setArt(art: String?) {
        this.art = art
    }

    override fun getRefreshing(): Int = refreshing

    override fun setRefreshing(refreshing: Int) {
        this.refreshing = refreshing
    }

    override fun getType(): String? = type

    override fun setType(type: String?) {
        this.type = type
    }

    override fun getAgent(): String? = agent

    override fun setAgent(agent: String?) {
        this.agent = agent
    }

    override fun getScanner(): String? = scanner

    override fun setScanner(scanner: String?) {
        this.scanner = scanner
    }

    override fun getLanguage(): String? = language

    override fun setLanguage(language: String?) {
        this.language = language
    }

    override fun getUuid(): String? = uuid

    override fun setUuid(uuid: String?) {
        this.uuid = uuid
    }

    override fun getUpdatedAt(): Long = updatedAt

    override fun setUpdatedAt(updatedAt: Long) {
        this.updatedAt = updatedAt
    }

    override fun getCreatedAt(): Long = createdAt

    override fun setCreatedAt(createdAt: Long) {
        this.createdAt = createdAt
    }

    override fun getLocations(): MutableList<ILocation> = locationList

    override fun setLocation(location: MutableList<ILocation>) {
        locationList = location
    }

    override fun setLocations(locations: MutableList<ILocation>) {
        locationList = locations
    }

    override fun getPrompt(): String? = prompt

    override fun setPrompt(prompt: String?) {
        this.prompt = prompt
    }

    override fun getSearch(): String? = search

    override fun setSearch(search: String?) {
        this.search = search
    }
}
