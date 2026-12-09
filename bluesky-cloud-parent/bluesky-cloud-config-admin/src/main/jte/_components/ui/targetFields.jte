@import io.github.luversof.cloud.config.admin.ConfigTarget
@param ConfigTarget target
<input type="hidden" name="application" value="${target.application()}">
<input type="hidden" name="profile" value="${target.profileKey()}">
<input type="hidden" name="label" value="${target.label()}">
