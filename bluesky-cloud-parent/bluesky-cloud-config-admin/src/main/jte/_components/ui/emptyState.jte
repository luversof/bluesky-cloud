@param String message
@param int colspan = 0
@if(colspan > 0)
	<tr><td class="hint py-8 text-center" colspan="${colspan}">${message}</td></tr>
@else
	<p class="hint py-8 text-center">${message}</p>
@endif
