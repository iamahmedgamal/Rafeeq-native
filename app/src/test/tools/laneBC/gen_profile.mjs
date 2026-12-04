import * as F from './cp_full/communityProfile.js'
import * as P from './cp_play/communityProfile.js'
import fs from 'fs'
const q=s=>s==null?'null':'"'+String(s).replace(/\\/g,'\\\\').replace(/"/g,'\\"').replace(/\$/g,'\\$')+'"'
const b=v=>v?'true':'false'
let o=`// GENERATED from legacy src/utils/communityProfile.js by gen_profile.mjs. Do not edit by hand.
package eg.rafeeq.app.community

data class Avatar(val id: String, val label: String, val labelPlay: String, val gender: String, val bg: Long, val fg: Long, val accent: Long, val shape: String, val anim: String?, val proOnly: Boolean, val vipOnly: Boolean) {
    fun label(healthFeatures: Boolean) = if (healthFeatures) label else labelPlay
}
data class Frame(val id: String, val label: String, val labelPlay: String, val proOnly: Boolean, val vipOnly: Boolean) { fun label(h: Boolean) = if (h) label else labelPlay }
data class Emote(val id: String, val label: String, val labelPlay: String, val icon: String, val proOnly: Boolean, val vipOnly: Boolean) { fun label(h: Boolean) = if (h) label else labelPlay }
data class Tier(val id: String, val min: Int, val label: String)
data class BadgeDef(val id: String, val label: String, val labelPlay: String, val proOnly: Boolean) { fun label(h: Boolean) = if (h) label else labelPlay }
data class Room(val id: String, val label: String, val desc: String, val descPlay: String) { fun desc(h: Boolean) = if (h) desc else descPlay }
data class PostTag(val id: String, val label: String)
data class Gender(val id: String, val label: String)

object CommunityData {
`
const hex=h=>'0xFF'+h.slice(1).toUpperCase()+'L'
o+=`    val AVATARS: List<Avatar> = listOf(\n`+F.AVATARS.map((a,i)=>`        Avatar(${q(a.id)}, ${q(a.label)}, ${q(P.AVATARS[i].label)}, ${q(a.gender)}, ${hex(a.bg)}, ${hex(a.fg)}, ${hex(a.accent)}, ${q(a.shape)}, ${q(a.anim)}, ${b(a.proOnly)}, ${b(a.vipOnly)})`).join(',\n')+`\n    )\n`
o+=`    val FRAMES: List<Frame> = listOf(\n`+F.AVATAR_FRAMES.map((a,i)=>`        Frame(${q(a.id)}, ${q(a.label)}, ${q(P.AVATAR_FRAMES[i].label)}, ${b(a.proOnly)}, ${b(a.vipOnly)})`).join(',\n')+`\n    )\n`
o+=`    val EMOTES: List<Emote> = listOf(\n`+F.SPECIAL_EMOTES.map((a,i)=>`        Emote(${q(a.id)}, ${q(a.label)}, ${q(P.SPECIAL_EMOTES[i].label)}, ${q(a.icon)}, ${b(a.proOnly)}, ${b(a.vipOnly)})`).join(',\n')+`\n    )\n`
o+=`    val TIERS: List<Tier> = listOf(\n`+F.TIERS.map(a=>`        Tier(${q(a.id)}, ${a.min}, ${q(a.label)})`).join(',\n')+`\n    )\n`
o+=`    val BADGES: Map<String, BadgeDef> = linkedMapOf(\n`+Object.entries(F.BADGE_DEFS).map(([k,a])=>`        ${q(k)} to BadgeDef(${q(a.id)}, ${q(a.label)}, ${q(P.BADGE_DEFS[k].label)}, ${b(a.proOnly)})`).join(',\n')+`\n    )\n`
o+=`    val ROOMS: List<Room> = listOf(\n`+F.COMMUNITY_ROOMS.map((a,i)=>`        Room(${q(a.id)}, ${q(a.label)}, ${q(a.desc)}, ${q(P.COMMUNITY_ROOMS[i].desc)})`).join(',\n')+`\n    )\n`
o+=`    val POST_TAGS: List<PostTag> = listOf(\n`+F.POST_TAGS.map(a=>`        PostTag(${q(a.id)}, ${q(a.label)})`).join(',\n')+`\n    )\n`
o+=`    val GENDERS: List<Gender> = listOf(\n`+F.GENDERS.map(a=>`        Gender(${q(a.id)}, ${q(a.label)})`).join(',\n')+`\n    )\n`
o+=`    const val POINTS_POST = ${F.POINTS_RULES.post}; const val POINTS_COMMENT = ${F.POINTS_RULES.comment}; const val POINTS_LIKE = ${F.POINTS_RULES.like}\n    const val POINTS_BEST_ANSWER = ${F.POINTS_RULES.bestAnswer}; const val DAILY_ACTION_CAP = ${F.POINTS_RULES.dailyActionCap}; const val DAILY_LIKE_CAP = ${F.POINTS_RULES.dailyLikeCap}\n`
o+=`}\n`
fs.writeFileSync('../kt/src/CommunityData.kt',o)
// shared fixtures for logic
const U=await import('/tmp/legc/c/usernames.js').catch(()=>null)
console.log(F.AVATARS.length,F.AVATAR_FRAMES.length,F.SPECIAL_EMOTES.length)
import * as UU from './cp_full/usernames.js'
fs.appendFileSync('../kt/src/CommunityData.kt',`\n/** GENERATED from legacy usernames.js RESERVED_USERNAMES. */\nval RESERVED_USERNAMES: List<String> = listOf(\n${UU.RESERVED_USERNAMES.map(q).map(s=>'    '+s).join(',\n')}\n)\n`)
