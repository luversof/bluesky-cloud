@import io.github.luversof.cloud.config.admin.PropertyEntry.Change
@param Change change
!{var tone = switch (change) { case ADDED -> "badge-success"; case CHANGED -> "badge-warning"; case DELETED -> "badge-error"; case UNCHANGED -> "badge-ghost"; };}
<span class="badge badge-sm ${tone} whitespace-nowrap">${change.label()}</span>
